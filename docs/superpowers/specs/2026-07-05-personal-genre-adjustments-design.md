# Per-User Personal Genre Adjustments — Design

**Date:** 2026-07-05
**Branch:** `feature/personal-adjustments`

## Problem

The adaptive feedback loop in `EmotionContentMatrix` is **global**. Every user's
LIKE/DISLIKE moves the same shared `WEIGHT_ADJUSTMENTS` overlay. When the crowd
likes Pop while HAPPY, the Pop weight saturates to `1.0` for everyone, and an
individual who repeatedly *dislikes* Pop is overruled by the majority
("tyranny of the majority" / popularity bias).

## Goal

Add a second, **per-user** adjustment layer, persisted in the database and
applied *on top of* the global overlay. Final per-genre weight:

```
effectiveWeight = clamp01( baseWeight + globalAdjustment + personalAdjustment )
```

The personal delta is applied at the same layer as the global overlay (the
emotion weight), before the existing confidence blend and the final `[0,1]`
cap. There is exactly **one** clamp on the combined weight — no double-clamping.

## Architecture Notes (as-is)

- `scoreSpotify` / `scoreTmdb` are **not** called from `RecommendationService`.
  They are called inside `SpotifyService.getRecommendations` and
  `TmdbService.getRecommendations`, both of which already receive
  `UserPreference prefs`. The emotion score arrives back in
  `RecommendationService` pre-baked as `rec.get("score")`.
- `submitFeedback` writes matrix feedback only for **music** (a track's genre
  string). Movies use type-level feedback and never call
  `updateMatrixWeightOnFeedback`.

## Design Decisions

- **Threading:** add a `Map<String,Double> personalAdjustments` parameter to
  `scoreSpotify` / `scoreTmdb` (stateless matrix). The external services pull
  `prefs.getPersonalAdjustments()` and pass it. Keep 3-arg overloads that
  delegate with an empty map for backward compatibility.
- **Movie scope:** thread the param into `scoreTmdb` for symmetry and apply it
  if present, but continue populating `personalAdjustments` **only** from music
  feedback. `scoreTmdb`'s personal effect is a deliberate no-op until movie
  per-genre feedback exists.
- **Key format:** `"EMOTION:genre"` — `EMOTION` = `Emotion.name()` (e.g.
  `HAPPY`); `genre` = lowercased/trimmed genre string for music, or the genre-id
  string for movies (future). Example: `"HAPPY:pop"`.
- **Stored cumulative clamp:** the per-key stored value is clamped to
  `[-1.0, 1.0]` so it cannot grow unboundedly. The final effective weight is
  still clamped to `[0,1]` inside the matrix.
- **Lazy creation:** if a user has no `UserPreference` when they submit
  feedback, `submitFeedback` creates one linked to `rec.getUser()`, so
  personalization starts even for users who never set explicit preferences.

## Components & Changes

### 1. `entity/UserPreference.java`
Add:
```java
@ElementCollection
@CollectionTable(name = "personal_genre_adjustments",
        joinColumns = @JoinColumn(name = "preference_id"))
@MapKeyColumn(name = "emotion_genre_key")
@Column(name = "adjustment")
@Builder.Default
private Map<String, Double> personalAdjustments = new HashMap<>();
```
(`ddl-auto: update` creates the `personal_genre_adjustments` collection table.)

### 2. `service/EmotionContentMatrix.java`
- New signatures:
  - `scoreSpotify(Emotion, double, List<String>, Map<String,Double> personalAdjustments)`
  - `scoreTmdb(Emotion, double, List<Integer>, Map<String,Double> personalAdjustments)`
- Keep 3-arg overloads delegating with `Map.of()`.
- New private helper `personalAdj(Map<String,Double> map, Emotion emotion, String genreKey)`
  → returns `map.get(emotion.name() + ":" + genreKey)` or `0.0` when null/absent.
- `scoreSpotify`: extend the existing `getEffectiveWeight` path to add the
  personal delta to `base + globalAdj` before the single clamp.
- `scoreTmdb`: `emotionWeight = clamp01(base + personalAdj(map, emotion, genreId))`.

### 3. `service/external/SpotifyService.java` & `TmdbService.java`
At each scoring call site compute once:
```java
Map<String,Double> personal = (prefs != null) ? prefs.getPersonalAdjustments() : null;
```
and pass it to the 4-arg score call.

### 4. `service/RecommendationService.submitFeedback`
After the unchanged global `updateMatrixWeightOnFeedback` call, for MUSIC recs
with genre + emotion:
1. `UserPreference prefs = userPreferenceRepository.findByUserId(userId)` —
   create + link to `rec.getUser()` if absent.
2. `key = emotion.name() + ":" + genre.toLowerCase().trim()`.
3. `delta = isPositive ? +0.05 : -0.05`.
4. `merge(key, delta, Double::sum)`, then clamp the stored value to `[-1.0, 1.0]`.
5. `userPreferenceRepository.save(prefs)`.

## Data Flow

```
submitFeedback (music LIKE/DISLIKE)
  ├─ EmotionContentMatrix.updateMatrixWeightOnFeedback  (global overlay, unchanged)
  └─ UserPreference.personalAdjustments["EMOTION:genre"] += ±0.05  → save

generateRecommendations
  └─ SpotifyService/TmdbService.getRecommendations(prefs)
       └─ scoreSpotify/scoreTmdb(emotion, conf, genres, prefs.personalAdjustments)
            └─ clamp01(base + globalAdj + personalAdj) → blend → cap[0,1]
```

## Error Handling / Edge Cases

- Null/absent personal map or missing key → `0.0` delta (no-op).
- Genre unmapped in base matrix but present as a personal key → treated as base
  `0.0` then + personal, consistent with the existing global-overlay behaviour.
- Final effective weight always clamped to `[0,1]`.

## Testing

**`EmotionContentMatrixTest`** (new `@Nested` group):
- personal LIKE raises effective weight; personal DISLIKE lowers it.
- **Counteraction:** drive global `HAPPY:soul` (base `0.65`) up to `1.0` via
  repeated `updateMatrixWeightOnFeedback`, then a personal map
  `{"HAPPY:soul": -0.30}` pulls the score to `~0.70` — proves personal
  overrides the saturated crowd weight.
- null / empty personal map is a no-op (equals 3-arg result).
- final clamp holds (large personal values stay within `[0,1]`).
- existing 3-arg tests stay green via the overload.

**`RecommendationServiceTest`** (`submitFeedback` group):
- stub `userPreferenceRepository.findByUserId`; LIKED music → captured saved
  `UserPreference` has `HAPPY:pop → +0.05`; DISLIKED → `-0.05`.
- movie feedback leaves `personalAdjustments` untouched.
- no existing `UserPreference` → one is created and saved.

## Build / Verification

- Compile & run via **`docker compose up --build -d`** (not Maven), per user
  preference. The user runs the build.
```
