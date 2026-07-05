# Per-User Personal Genre Adjustments Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a persisted per-user genre-adjustment layer applied on top of the global crowd overlay, so an individual's likes/dislikes override the majority.

**Architecture:** `UserPreference` gains a `Map<String,Double> personalAdjustments` keyed `"EMOTION:genre"`. `EmotionContentMatrix.scoreSpotify/scoreTmdb` take this map and fold it into the emotion weight: `clamp01(base + globalAdj + personalAdj)`, one clamp, before the existing confidence blend. `SpotifyService`/`TmdbService` pull the map from `prefs` and pass it. `RecommendationService.submitFeedback` writes ±0.05 per music like/dislike and saves the entity.

**Tech Stack:** Spring Boot (Java 21), JPA/Hibernate (`ddl-auto: update`), JUnit 5, AssertJ, Mockito.

## Global Constraints

- Do **not** build with Maven. Compilation is verified by the user running `docker compose up --build -d` (backend Dockerfile compiles with `-DskipTests`, so the Docker build does **not** run JUnit tests — unit tests are run by the user in their environment/IDE).
- Do **not** commit anything. Never reference AI/Claude in commit messages, comments, code, or edits. Leave commits to the user.
- Final effective genre weight must stay clamped to `[0.0, 1.0]`.
- Stored cumulative personal value per key clamped to `[-1.0, 1.0]`.
- Key format: `Emotion.name() + ":" + normalizedGenre` (music genre lowercased/trimmed; movie genre-id as string, future use).
- Feedback delta: `±0.05`.
- Keep backward-compatible 3-arg overloads of `scoreSpotify`/`scoreTmdb`.

---

### Task 1: Add `personalAdjustments` to `UserPreference`

**Files:**
- Modify: `backend/src/main/java/com/moodmatch/entity/UserPreference.java`

**Interfaces:**
- Consumes: nothing.
- Produces: `Map<String,Double> UserPreference.getPersonalAdjustments()` / `setPersonalAdjustments(Map)` (Lombok-generated); builder default is an empty `HashMap`.

- [ ] **Step 1: Add the imports**

In `UserPreference.java`, the existing imports include `java.util.ArrayList` and `java.util.List`. Add below them:

```java
import java.util.HashMap;
import java.util.Map;
```

- [ ] **Step 2: Add the field**

Immediately after the `preferredMovieGenres` `@ElementCollection` block (ends line ~49, before the `@Enumerated ... moodStrategy` field), insert:

```java
    @ElementCollection
    @CollectionTable(name = "personal_genre_adjustments", joinColumns = @JoinColumn(name = "preference_id"))
    @MapKeyColumn(name = "emotion_genre_key")
    @Column(name = "adjustment")
    @Builder.Default
    private Map<String, Double> personalAdjustments = new HashMap<>();
```

(`jakarta.persistence.*` is already wildcard-imported, so `@MapKeyColumn` resolves.)

- [ ] **Step 3: Verify compilation**

This field is exercised by the Task 2 and Task 4 tests. No standalone test. Compilation is confirmed at the end via `docker compose up --build -d` (user-run).

---

### Task 2: Personal overlay in `EmotionContentMatrix` (TDD)

**Files:**
- Modify: `backend/src/main/java/com/moodmatch/service/EmotionContentMatrix.java`
- Test: `backend/src/test/java/com/moodmatch/service/EmotionContentMatrixTest.java`

**Interfaces:**
- Consumes: `Map<String,Double> personalAdjustments` (may be null/empty), keyed `"EMOTION:genre"`.
- Produces:
  - `double scoreSpotify(Emotion, double, List<String>, Map<String,Double>)`
  - `double scoreTmdb(Emotion, double, List<Integer>, Map<String,Double>)`
  - 3-arg overloads of both delegating with `Map.of()`.
  - private `double personalAdj(Map<String,Double>, Emotion, String genreKey)`.

- [ ] **Step 1: Write the failing tests**

Add this `@Nested` class inside `EmotionContentMatrixTest` (after the `Feedback` nested class, before the final closing brace). Note the existing `@BeforeEach clearFeedbackOverlay()` already resets the global overlay for every test.

```java
    @Nested
    @DisplayName("personal adjustments")
    class PersonalAdjustments {

        @Test
        @DisplayName("personal LIKE raises the effective Spotify weight")
        void personalRaisesSpotify() {
            // HAPPY -> "soul" base = 0.65; personal +0.20 -> 0.85
            Map<String, Double> personal = Map.of("HAPPY:soul", 0.20);
            double score = EmotionContentMatrix.scoreSpotify(
                    Emotion.HAPPY, 1.0, List.of("soul"), personal);
            assertThat(score).isCloseTo(0.85, within(1e-6));
        }

        @Test
        @DisplayName("personal DISLIKE lowers the effective Spotify weight")
        void personalLowersSpotify() {
            Map<String, Double> personal = Map.of("HAPPY:soul", -0.20);
            double score = EmotionContentMatrix.scoreSpotify(
                    Emotion.HAPPY, 1.0, List.of("soul"), personal);
            assertThat(score).isCloseTo(0.45, within(1e-6));
        }

        @Test
        @DisplayName("personal DISLIKE counteracts a saturated global LIKE")
        void personalCounteractsGlobalCrowd() {
            // Crowd drives HAPPY:soul (base 0.65) up to the 1.0 ceiling.
            for (int i = 0; i < 20; i++) {
                EmotionContentMatrix.updateMatrixWeightOnFeedback(Emotion.HAPPY, "soul", true);
            }
            double crowdOnly = EmotionContentMatrix.scoreSpotify(Emotion.HAPPY, 1.0, List.of("soul"));
            assertThat(crowdOnly).isCloseTo(1.0, within(1e-6)); // global saturated

            // A single user who dislikes soul: personal -0.30 pulls it back down.
            Map<String, Double> personal = Map.of("HAPPY:soul", -0.30);
            double withPersonal = EmotionContentMatrix.scoreSpotify(
                    Emotion.HAPPY, 1.0, List.of("soul"), personal);
            // base 0.65 + global (clamped so effective was 1.0 => global adj 0.35) + personal -0.30 = 0.70
            assertThat(withPersonal).isCloseTo(0.70, within(1e-6));
            assertThat(withPersonal).isLessThan(crowdOnly);
        }

        @Test
        @DisplayName("null/empty personal map equals the 3-arg result")
        void nullPersonalIsNoOp() {
            double threeArg = EmotionContentMatrix.scoreSpotify(Emotion.HAPPY, 1.0, List.of("soul"));
            double nullMap = EmotionContentMatrix.scoreSpotify(Emotion.HAPPY, 1.0, List.of("soul"), null);
            double emptyMap = EmotionContentMatrix.scoreSpotify(Emotion.HAPPY, 1.0, List.of("soul"), Map.of());
            assertThat(nullMap).isCloseTo(threeArg, within(1e-9));
            assertThat(emptyMap).isCloseTo(threeArg, within(1e-9));
        }

        @Test
        @DisplayName("effective weight is clamped to [0,1] despite a large personal value")
        void personalClampedToCeiling() {
            Map<String, Double> personal = Map.of("HAPPY:soul", 5.0);
            double score = EmotionContentMatrix.scoreSpotify(
                    Emotion.HAPPY, 1.0, List.of("soul"), personal);
            assertThat(score).isCloseTo(1.0, within(1e-9));
        }

        @Test
        @DisplayName("personal adjustment applies to TMDB emotion weight")
        void personalAdjustsTmdb() {
            // HAPPY -> Comedy(35) base = 1.00; personal -0.40 -> 0.60
            Map<String, Double> personal = Map.of("HAPPY:35", -0.40);
            double score = EmotionContentMatrix.scoreTmdb(
                    Emotion.HAPPY, 1.0, List.of(35), personal);
            assertThat(score).isCloseTo(0.60, within(1e-6));
        }
    }
```

Add the import at the top of the test file (after `import java.util.List;`):

```java
import java.util.Map;
```

- [ ] **Step 2: Run tests to verify they fail**

The tests reference 4-arg `scoreSpotify`/`scoreTmdb` that don't exist yet — the test file will not compile. Confirm the new methods are the missing symbols (compile error on the 4-arg calls). Run in your environment/IDE test runner (not Maven per constraints); expected: compilation failure "method scoreSpotify cannot be applied to given types".

- [ ] **Step 3: Add the `personalAdj` helper**

In `EmotionContentMatrix.java`, immediately after the `getEffectiveWeight` method (ends ~line 246), add:

```java
    /**
     * Per-user personal adjustment for a genre under an emotion.
     * Key format: "EMOTION:genre". Returns 0.0 when absent or the map is null.
     */
    private static double personalAdj(Map<String, Double> personalAdjustments, Emotion emotion, String genreKey) {
        if (personalAdjustments == null || personalAdjustments.isEmpty()) return 0.0;
        Double adj = personalAdjustments.get(emotion.name() + ":" + genreKey);
        return adj != null ? adj : 0.0;
    }
```

- [ ] **Step 4: Fold personal into `getEffectiveWeight`**

Replace the entire existing `getEffectiveWeight` method:

```java
    private static double getEffectiveWeight(Map<String, Double> baseWeights, Emotion emotion, String genre) {
        double base = baseWeights.getOrDefault(genre, -1.0);
        ConcurrentHashMap<String, Double> adjustments = WEIGHT_ADJUSTMENTS.get(emotion);
        if (adjustments != null) {
                Double adj = adjustments.get(genre);
                if (adj != null) {
                        if (base < 0) base = 0.0; // genre was unmapped, now has an adjustment
                        return Math.max(0.0, Math.min(1.0, base + adj));
                }
        }
        return base;
    }
```

with the version that also adds the personal delta under a single clamp:

```java
    private static double getEffectiveWeight(Map<String, Double> baseWeights, Emotion emotion, String genre,
                    Map<String, Double> personalAdjustments) {
        double base = baseWeights.getOrDefault(genre, -1.0);
        ConcurrentHashMap<String, Double> adjustments = WEIGHT_ADJUSTMENTS.get(emotion);
        double globalAdj = (adjustments != null && adjustments.get(genre) != null) ? adjustments.get(genre) : 0.0;
        double personal = personalAdj(personalAdjustments, emotion, genre);
        if (globalAdj != 0.0 || personal != 0.0) {
                if (base < 0) base = 0.0; // unmapped genre now has an adjustment
                return Math.max(0.0, Math.min(1.0, base + globalAdj + personal));
        }
        return base; // may be the -1 sentinel meaning "unmapped, no adjustment"
    }
```

- [ ] **Step 5: Add the 4-arg + 3-arg `scoreTmdb`**

Replace the existing `scoreTmdb` method (starts ~line 260) with the 4-arg version plus a delegating 3-arg overload:

```java
    public static double scoreTmdb(Emotion emotion, double confidence, List<Integer> genreIds) {
        return scoreTmdb(emotion, confidence, genreIds, Map.of());
    }

    public static double scoreTmdb(Emotion emotion, double confidence, List<Integer> genreIds,
                    Map<String, Double> personalAdjustments) {
        if (genreIds == null || genreIds.isEmpty())
                return 0.0;

        Map<Integer, Double> emotionWeights = TMDB_GENRE_WEIGHTS.getOrDefault(emotion, Map.of());

        double bestScore = 0.0;
        for (Integer genreId : genreIds) {
                double emotionWeight = emotionWeights.getOrDefault(genreId, 0.0);
                // Per-user overlay on the emotion weight, single clamp to [0,1].
                emotionWeight = Math.max(0.0, Math.min(1.0,
                                emotionWeight + personalAdj(personalAdjustments, emotion, String.valueOf(genreId))));
                double neutralWeight = TMDB_NEUTRAL_WEIGHTS.getOrDefault(genreId, 0.0);
                // Blend: high confidence → pure emotion; low confidence → drift to neutral
                double blendedWeight = confidence * emotionWeight + (1.0 - confidence) * neutralWeight;
                bestScore = Math.max(bestScore, blendedWeight);
        }

        return Math.min(bestScore, 1.0);
    }
```

- [ ] **Step 6: Add the 4-arg + 3-arg `scoreSpotify`**

Replace the existing `scoreSpotify` method (starts ~line 289) with the 4-arg version plus a delegating 3-arg overload. The only changes from the original body are the two `getEffectiveWeight(...)` calls, which now pass `personalAdjustments`:

```java
    public static double scoreSpotify(Emotion emotion, double confidence, List<String> artistGenres) {
        return scoreSpotify(emotion, confidence, artistGenres, Map.of());
    }

    public static double scoreSpotify(Emotion emotion, double confidence, List<String> artistGenres,
                    Map<String, Double> personalAdjustments) {
        if (artistGenres == null || artistGenres.isEmpty())
                return confidence * 0.3; // small default

        Map<String, Double> emotionWeights = SPOTIFY_GENRE_WEIGHTS.getOrDefault(emotion, Map.of());

        double bestScore = 0.0;
        for (String genre : artistGenres) {
                String normalizedGenre = genre.toLowerCase().trim();

                // --- Emotion weight: exact match first (base + global + personal), then substring scan ---
                double emotionWeight = getEffectiveWeight(emotionWeights, emotion, normalizedGenre, personalAdjustments);
                if (emotionWeight < 0) {
                        // No exact match — scan matrix keys for substring containment
                        emotionWeight = 0.0;
                        for (Map.Entry<String, Double> entry : emotionWeights.entrySet()) {
                                double effectiveEntry = getEffectiveWeight(emotionWeights, emotion, entry.getKey(), personalAdjustments);
                                if (effectiveEntry < 0) effectiveEntry = entry.getValue();
                                if (normalizedGenre.contains(entry.getKey())) {
                                        emotionWeight = Math.max(emotionWeight, effectiveEntry);
                                }
                        }
                }

                // --- Neutral weight: exact match first, then substring scan ---
                double neutralWeight = SPOTIFY_NEUTRAL_WEIGHTS.getOrDefault(normalizedGenre, -1.0);
                if (neutralWeight < 0) {
                        neutralWeight = 0.0;
                        for (Map.Entry<String, Double> entry : SPOTIFY_NEUTRAL_WEIGHTS.entrySet()) {
                                if (normalizedGenre.contains(entry.getKey())) {
                                        neutralWeight = Math.max(neutralWeight, entry.getValue());
                                }
                        }
                }

                double blendedWeight = confidence * emotionWeight + (1.0 - confidence) * neutralWeight;
                bestScore = Math.max(bestScore, blendedWeight);
        }

        return Math.min(bestScore, 1.0);
    }
```

- [ ] **Step 7: Run the matrix tests to verify they pass**

Run `EmotionContentMatrixTest` in your environment/IDE runner. Expected: all tests pass — the new `PersonalAdjustments` group **and** the pre-existing `ScoreTmdb`, `ScoreSpotify`, `Feedback` groups (they now hit the 3-arg overloads).

- [ ] **Step 8: Checkpoint (no commit)**

Do not commit. Pause for review of the matrix changes before wiring the call sites.

---

### Task 3: Pass the map from the external services

**Files:**
- Modify: `backend/src/main/java/com/moodmatch/service/external/TmdbService.java:90`
- Modify: `backend/src/main/java/com/moodmatch/service/external/SpotifyService.java:223`

**Interfaces:**
- Consumes: `UserPreference prefs` (already a method param in both `getRecommendations`), `getPersonalAdjustments()` from Task 1, 4-arg score methods from Task 2.
- Produces: no new signatures — same `getRecommendations` outputs.

- [ ] **Step 1: TmdbService — compute and pass the map**

In `TmdbService.getRecommendations`, replace line 90:

```java
            double emotionScore = EmotionContentMatrix.scoreTmdb(emotion, confidence, genreIds);
```

with:

```java
            java.util.Map<String, Double> personal = (prefs != null) ? prefs.getPersonalAdjustments() : null;
            double emotionScore = EmotionContentMatrix.scoreTmdb(emotion, confidence, genreIds, personal);
```

(Uses fully-qualified `java.util.Map` to avoid touching the import block; `prefs` is already in scope as a method parameter.)

- [ ] **Step 2: SpotifyService — compute and pass the map**

In `SpotifyService.getRecommendations`, replace line 223:

```java
            double emotionScore = EmotionContentMatrix.scoreSpotify(emotion, confidence, sourceGenres);
```

with:

```java
            java.util.Map<String, Double> personal = (prefs != null) ? prefs.getPersonalAdjustments() : null;
            double emotionScore = EmotionContentMatrix.scoreSpotify(emotion, confidence, sourceGenres, personal);
```

- [ ] **Step 3: Verify compilation**

No unit tests target these two lines directly (`RecommendationServiceTest` mocks both services). Compilation is confirmed at the end via `docker compose up --build -d` (user-run).

- [ ] **Step 4: Checkpoint (no commit)**

Do not commit. Pause for review.

---

### Task 4: Write personal adjustments in `submitFeedback` (TDD)

**Files:**
- Modify: `backend/src/main/java/com/moodmatch/service/RecommendationService.java` (`submitFeedback`, lines 254–284)
- Test: `backend/src/test/java/com/moodmatch/service/RecommendationServiceTest.java` (`Feedback` nested class)

**Interfaces:**
- Consumes: `userPreferenceRepository.findByUserId(Long)` → `Optional<UserPreference>` (already injected), `UserPreference.getPersonalAdjustments()/setUser(...)` from Task 1.
- Produces: `submitFeedback` side effect — saves a `UserPreference` whose `personalAdjustments` gained `±0.05` at key `"EMOTION:genre"` for music feedback only.

- [ ] **Step 1: Write the failing tests**

Add these tests inside the existing `Feedback` nested class in `RecommendationServiceTest`. They need a `UserPreference` fixture and an `ArgumentCaptor<UserPreference>`.

```java
        @Test
        @DisplayName("LIKED music adds +0.05 personal adjustment for EMOTION:genre and saves prefs")
        void musicLikedWritesPersonalAdjustment() {
            EmotionRecord record = emotionRecord(Emotion.HAPPY, 80.0);
            MusicRecommendation rec = MusicRecommendation.builder()
                    .user(user).emotionRecord(record).genre("pop").title("t").artist("A").build();
            when(recommendationRepository.findById(5L)).thenReturn(Optional.of(rec));
            UserPreference prefs = UserPreference.builder().user(user).build();
            when(userPreferenceRepository.findByUserId(USER_ID)).thenReturn(Optional.of(prefs));

            try (MockedStatic<EmotionContentMatrix> matrix = mockStatic(EmotionContentMatrix.class)) {
                recommendationService.submitFeedback(USER_ID, 5L, RecommendationFeedback.LIKED);
            }

            ArgumentCaptor<UserPreference> saved = ArgumentCaptor.forClass(UserPreference.class);
            verify(userPreferenceRepository).save(saved.capture());
            assertThat(saved.getValue().getPersonalAdjustments())
                    .containsEntry("HAPPY:pop", 0.05);
        }

        @Test
        @DisplayName("DISLIKED music subtracts 0.05 personal adjustment")
        void musicDislikedWritesNegativeAdjustment() {
            EmotionRecord record = emotionRecord(Emotion.SAD, 80.0);
            MusicRecommendation rec = MusicRecommendation.builder()
                    .user(user).emotionRecord(record).genre("emo").title("t").artist("A").build();
            when(recommendationRepository.findById(5L)).thenReturn(Optional.of(rec));
            UserPreference prefs = UserPreference.builder().user(user).build();
            when(userPreferenceRepository.findByUserId(USER_ID)).thenReturn(Optional.of(prefs));

            try (MockedStatic<EmotionContentMatrix> matrix = mockStatic(EmotionContentMatrix.class)) {
                recommendationService.submitFeedback(USER_ID, 5L, RecommendationFeedback.DISLIKED);
            }

            ArgumentCaptor<UserPreference> saved = ArgumentCaptor.forClass(UserPreference.class);
            verify(userPreferenceRepository).save(saved.capture());
            assertThat(saved.getValue().getPersonalAdjustments())
                    .containsEntry("SAD:emo", -0.05);
        }

        @Test
        @DisplayName("repeated likes accumulate on the same EMOTION:genre key")
        void personalAdjustmentAccumulates() {
            EmotionRecord record = emotionRecord(Emotion.HAPPY, 80.0);
            MusicRecommendation rec = MusicRecommendation.builder()
                    .user(user).emotionRecord(record).genre("pop").title("t").artist("A").build();
            when(recommendationRepository.findById(5L)).thenReturn(Optional.of(rec));
            UserPreference prefs = UserPreference.builder().user(user).build();
            prefs.getPersonalAdjustments().put("HAPPY:pop", 0.05);
            when(userPreferenceRepository.findByUserId(USER_ID)).thenReturn(Optional.of(prefs));

            try (MockedStatic<EmotionContentMatrix> matrix = mockStatic(EmotionContentMatrix.class)) {
                recommendationService.submitFeedback(USER_ID, 5L, RecommendationFeedback.LIKED);
            }

            assertThat(prefs.getPersonalAdjustments()).containsEntry("HAPPY:pop", 0.10);
        }

        @Test
        @DisplayName("creates a UserPreference when the user has none")
        void createsPrefsWhenAbsent() {
            EmotionRecord record = emotionRecord(Emotion.HAPPY, 80.0);
            MusicRecommendation rec = MusicRecommendation.builder()
                    .user(user).emotionRecord(record).genre("pop").title("t").artist("A").build();
            when(recommendationRepository.findById(5L)).thenReturn(Optional.of(rec));
            when(userPreferenceRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

            try (MockedStatic<EmotionContentMatrix> matrix = mockStatic(EmotionContentMatrix.class)) {
                recommendationService.submitFeedback(USER_ID, 5L, RecommendationFeedback.LIKED);
            }

            ArgumentCaptor<UserPreference> saved = ArgumentCaptor.forClass(UserPreference.class);
            verify(userPreferenceRepository).save(saved.capture());
            assertThat(saved.getValue().getUser()).isEqualTo(user);
            assertThat(saved.getValue().getPersonalAdjustments()).containsEntry("HAPPY:pop", 0.05);
        }

        @Test
        @DisplayName("movie feedback does not write personal adjustments")
        void movieFeedbackWritesNoPersonalAdjustment() {
            Recommendation rec = MovieRecommendation.builder()
                    .user(user).emotionRecord(emotionRecord(Emotion.HAPPY, 80.0))
                    .title("t").director("d").build();
            when(recommendationRepository.findById(5L)).thenReturn(Optional.of(rec));

            try (MockedStatic<EmotionContentMatrix> matrix = mockStatic(EmotionContentMatrix.class)) {
                recommendationService.submitFeedback(USER_ID, 5L, RecommendationFeedback.LIKED);
            }

            verify(userPreferenceRepository, never()).save(any());
        }
```

Note: the four existing `Feedback` tests do **not** stub `userPreferenceRepository`. With Mockito's default leniency in `MockitoExtension`, an un-stubbed `findByUserId` returns `Optional.empty()`. The new logic (Step 3) will then create-and-save a prefs entity in those existing LIKED-music tests too — but those tests only assert on the matrix mock and `recommendationRepository`, so they stay green. The `movieFeedback...`/`musicWithoutGenre...` existing tests never reach the personal block.

- [ ] **Step 2: Run tests to verify they fail**

Run `RecommendationServiceTest` in your environment/IDE runner. Expected: the new tests fail — `userPreferenceRepository.save(...)` is never called (assertion/verify failure), and `createsPrefsWhenAbsent` fails on the missing save.

- [ ] **Step 3: Add the personal-adjustment write to `submitFeedback`**

In `RecommendationService.submitFeedback`, the current adaptive block is:

```java
        if (rec instanceof MusicRecommendation musicRec
                && musicRec.getGenre() != null
                && rec.getEmotionRecord() != null) {
            Emotion emotion = rec.getEmotionRecord().getEmotion();
            boolean isPositive = (feedback == RecommendationFeedback.LIKED);
            EmotionContentMatrix.updateMatrixWeightOnFeedback(emotion, musicRec.getGenre(), isPositive);
            log.info("Adaptive feedback: {} weight for genre '{}' under emotion {} by {}",
                    isPositive ? "Increased" : "Decreased",
                    musicRec.getGenre(), emotion, isPositive ? "+0.05" : "-0.05");
        }
```

Insert the personal-layer logic right after the `log.info(...)` line, still inside the `if` block:

```java

            // ── Personal per-user overlay ───────────────────────────────────
            // Persisted on top of the global crowd overlay so an individual's
            // preference can override the majority. Key: "EMOTION:genre".
            UserPreference prefs = userPreferenceRepository.findByUserId(userId)
                    .orElseGet(() -> UserPreference.builder().user(rec.getUser()).build());
            String personalKey = emotion.name() + ":" + musicRec.getGenre().toLowerCase().trim();
            double personalDelta = isPositive ? 0.05 : -0.05;
            double updated = prefs.getPersonalAdjustments().getOrDefault(personalKey, 0.0) + personalDelta;
            updated = Math.max(-1.0, Math.min(1.0, updated)); // clamp stored cumulative value
            prefs.getPersonalAdjustments().put(personalKey, updated);
            userPreferenceRepository.save(prefs);
            log.info("Personal adjustment: {} -> {} for user {}", personalKey, updated, userId);
```

`UserPreference` is already imported in `RecommendationService` (line 17).

- [ ] **Step 4: Run the service tests to verify they pass**

Run `RecommendationServiceTest` in your environment/IDE runner. Expected: all tests pass, including the new personal-adjustment tests and the four pre-existing `Feedback` tests.

- [ ] **Step 5: Checkpoint (no commit)**

Do not commit. This completes the feature. Hand off for the compile verification below.

---

### Final Verification (user-run)

- [ ] User runs `docker compose up --build -d` from the repo root and confirms the backend image builds (compilation success). Because the Dockerfile uses `-DskipTests`, this confirms compilation only; the JUnit suites above are run separately in the user's environment/IDE.
- [ ] Because `ddl-auto: update`, Hibernate creates the new `personal_genre_adjustments` table on backend startup — confirm no schema errors in `docker compose logs backend`.

## Self-Review Notes

- **Spec coverage:** entity field (Task 1), matrix 4-arg methods + overloads + clamp + counteraction (Task 2), external-service threading (Task 3), `submitFeedback` write + lazy creation + `[-1,1]` cumulative clamp + music-only scope (Task 4), tests for both classes (Tasks 2 & 4). Movie personal effect is threaded but intentionally unpopulated — covered by `movieFeedbackWritesNoPersonalAdjustment`.
- **Type consistency:** `getPersonalAdjustments()` returns `Map<String,Double>`; keys `Emotion.name()+":"+genre` used identically in `personalAdj`, `submitFeedback`, and all tests (`HAPPY:pop`, `HAPPY:soul`, `HAPPY:35`, `SAD:emo`). 4-arg signatures match between definitions (Task 2) and call sites (Task 3) and tests.
- **No Maven / no commit / no AI mentions:** honored throughout; commit steps replaced with review checkpoints.
