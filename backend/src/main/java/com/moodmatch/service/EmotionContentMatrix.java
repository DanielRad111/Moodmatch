package com.moodmatch.service;

import com.moodmatch.enums.Emotion;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The mathematical heart of MoodMatch.
 *
 * All emotion-to-content matching is done here via weight matrices.
 * External APIs are used only as dumb data pipes — they supply metadata,
 * and the system decides what matches the user's emotion.
 *
 * CNN Confidence Blending:
 * effectiveWeight = confidence × emotionWeight + (1 - confidence) ×
 * neutralWeight
 *
 * High confidence (>80%) → pure emotion-targeted content.
 * Low confidence (<50%) → blended toward neutral/safe content.
 */
public class EmotionContentMatrix {

        // =========================================================================
        // TMDB: Emotion → Genre ID → Weight
        // =========================================================================
        // Genre IDs: 28=Action, 12=Adventure, 16=Animation, 35=Comedy, 80=Crime,
        // 99=Documentary, 18=Drama, 10751=Family, 14=Fantasy, 36=History,
        // 27=Horror, 10402=Music, 9648=Mystery, 10749=Romance, 878=Sci-Fi,
        // 10770=TV Movie, 53=Thriller, 10752=War, 37=Western
        // =========================================================================
        private static final Map<Emotion, Map<Integer, Double>> TMDB_GENRE_WEIGHTS = Map.of(
                        Emotion.HAPPY, Map.ofEntries(
                                        Map.entry(35, 1.00), // Comedy
                                        Map.entry(16, 0.85), // Animation
                                        Map.entry(10751, 0.75), // Family
                                        Map.entry(10402, 0.60), // Music
                                        Map.entry(10749, 0.55), // Romance
                                        Map.entry(12, 0.40), // Adventure
                                        Map.entry(14, 0.35), // Fantasy
                                        Map.entry(18, 0.15) // Drama (slight sadness tint)
                        ),
                        Emotion.SAD, Map.ofEntries(
                                        Map.entry(18, 1.00), // Drama
                                        Map.entry(10749, 0.75), // Romance
                                        Map.entry(10402, 0.50), // Music
                                        Map.entry(36, 0.40), // History
                                        Map.entry(10752, 0.30), // War
                                        Map.entry(10751, 0.20), // Family
                                        Map.entry(99, 0.20) // Documentary
                        ),
                        Emotion.ANGRY, Map.ofEntries(
                                        Map.entry(28, 1.00), // Action
                                        Map.entry(80, 0.85), // Crime
                                        Map.entry(53, 0.80), // Thriller
                                        Map.entry(10752, 0.65), // War
                                        Map.entry(37, 0.50), // Western
                                        Map.entry(18, 0.25) // Drama
                        ),
                        Emotion.FEAR, Map.ofEntries(
                                        Map.entry(27, 1.00), // Horror
                                        Map.entry(53, 0.80), // Thriller
                                        Map.entry(9648, 0.65), // Mystery
                                        Map.entry(878, 0.45), // Science Fiction
                                        Map.entry(80, 0.35) // Crime
                        ),
                        Emotion.SURPRISE, Map.ofEntries(
                                        Map.entry(9648, 1.00), // Mystery
                                        Map.entry(878, 0.85), // Science Fiction
                                        Map.entry(53, 0.75), // Thriller
                                        Map.entry(12, 0.60), // Adventure
                                        Map.entry(14, 0.50), // Fantasy
                                        Map.entry(35, 0.30) // Comedy (funny surprises)
                        ),
                        Emotion.DISGUST, Map.ofEntries(
                                        Map.entry(27, 1.00), // Horror
                                        Map.entry(80, 0.70), // Crime
                                        Map.entry(53, 0.55), // Thriller
                                        Map.entry(28, 0.35) // Action
                        ),
                        Emotion.NEUTRAL, Map.ofEntries(
                                        Map.entry(99, 1.00), // Documentary
                                        Map.entry(36, 0.80), // History
                                        Map.entry(18, 0.65), // Drama
                                        Map.entry(10751, 0.50), // Family
                                        Map.entry(10402, 0.45), // Music
                                        Map.entry(16, 0.40), // Animation
                                        Map.entry(12, 0.35) // Adventure
                        ));

        // Neutral genre weights — used for confidence blending
        private static final Map<Integer, Double> TMDB_NEUTRAL_WEIGHTS = TMDB_GENRE_WEIGHTS.get(Emotion.NEUTRAL);

        // =========================================================================
        // Spotify: Emotion → Artist Genre Tag → Weight
        // These are the genre strings Spotify attaches to artists.
        // =========================================================================
        private static final Map<Emotion, Map<String, Double>> SPOTIFY_GENRE_WEIGHTS = normalizeGenreKeys(Map.of(
                        Emotion.HAPPY, Map.ofEntries(
                                        Map.entry("pop", 1.00),
                                        Map.entry("dance pop", 0.95),
                                        Map.entry("happy hardcore", 0.90),
                                        Map.entry("electronic", 0.85),
                                        Map.entry("edm", 0.90),
                                        Map.entry("electro", 0.85),
                                        Map.entry("house", 0.80),
                                        Map.entry("indie pop", 0.85),
                                        Map.entry("funk", 0.80),
                                        Map.entry("disco", 0.75),
                                        Map.entry("hip hop", 0.70),
                                        Map.entry("rap", 0.85),
                                        Map.entry("trap", 0.80),
                                        Map.entry("soul", 0.65),
                                        Map.entry("r&b", 0.60),
                                        Map.entry("reggae", 0.55),
                                        Map.entry("tropical house", 0.55),
                                        Map.entry("electropop", 0.50),
                                        Map.entry("k-pop", 0.70),
                                        Map.entry("country", 0.65)),
                        Emotion.SAD, Map.ofEntries(
                                        Map.entry("emo", 1.00),
                                        Map.entry("sad pop", 1.00),
                                        Map.entry("folk", 0.90),
                                        Map.entry("singer-songwriter", 0.85),
                                        Map.entry("indie folk", 0.80),
                                        Map.entry("blues", 0.75),
                                        Map.entry("acoustic", 0.70),
                                        Map.entry("country", 0.60),
                                        Map.entry("chamber pop", 0.55),
                                        Map.entry("melancholia", 0.90),
                                        Map.entry("indie", 0.45)),
                        Emotion.ANGRY, Map.ofEntries(
                                        Map.entry("metal", 1.00),
                                        Map.entry("hard rock", 0.85),
                                        Map.entry("punk", 0.85),
                                        Map.entry("alternative metal", 0.80),
                                        Map.entry("rock", 0.75),
                                        Map.entry("rap", 0.70),
                                        Map.entry("hip hop", 0.65),
                                        Map.entry("industrial", 0.65),
                                        Map.entry("rage rap", 1.00),
                                        Map.entry("trap", 0.60)),
                        Emotion.FEAR, Map.ofEntries(
                                        Map.entry("dark ambient", 1.00),
                                        Map.entry("horror punk", 1.00),
                                        Map.entry("gothic", 0.85),
                                        Map.entry("black metal", 0.80),
                                        Map.entry("doom metal", 0.75),
                                        Map.entry("dark wave", 0.70),
                                        Map.entry("industrial", 0.65),
                                        Map.entry("noise", 0.60)),
                        Emotion.SURPRISE, Map.ofEntries(
                                        Map.entry("electronic", 0.85),
                                        Map.entry("experimental", 0.90),
                                        Map.entry("edm", 0.80),
                                        Map.entry("electro", 0.75),
                                        Map.entry("alternative", 0.70),
                                        Map.entry("art pop", 0.65),
                                        Map.entry("glitch", 0.85),
                                        Map.entry("hyperpop", 0.80)),
                        Emotion.DISGUST, Map.ofEntries(
                                        Map.entry("death metal", 1.00),
                                        Map.entry("grindcore", 0.95),
                                        Map.entry("noise", 0.85),
                                        Map.entry("hardcore", 0.80),
                                        Map.entry("black metal", 0.75),
                                        Map.entry("sludge metal", 0.70)),
                        Emotion.NEUTRAL, Map.ofEntries(
                                        Map.entry("ambient", 1.00),
                                        Map.entry("classical", 0.95),
                                        Map.entry("lo-fi", 0.85),
                                        Map.entry("jazz", 0.80),
                                        Map.entry("instrumental", 0.75),
                                        Map.entry("new age", 0.70),
                                        Map.entry("acoustic", 0.65),
                                        Map.entry("chill", 0.80),
                                        Map.entry("study music", 0.70),
                                        Map.entry("country", 0.60),
                                        Map.entry("hip hop", 0.55),
                                        Map.entry("rap", 0.50),
                                        Map.entry("trap", 0.45))));

        // Neutral Spotify weights — used for confidence blending
        private static final Map<String, Double> SPOTIFY_NEUTRAL_WEIGHTS = SPOTIFY_GENRE_WEIGHTS.get(Emotion.NEUTRAL);

        /**
         * Canonical spelling for a genre tag: lowercase, trimmed, hyphens as spaces.
         * The dataset uses hyphenated tags ("hip-hop") while the matrix keys use
         * spaces ("hip hop"); both incoming genres and matrix keys go through this
         * so lookups, substring matching, and feedback keys all agree.
         */
        public static String normalizeGenre(String genre) {
                return genre.toLowerCase().trim().replace('-', ' ');
        }

        private static Map<Emotion, Map<String, Double>> normalizeGenreKeys(Map<Emotion, Map<String, Double>> raw) {
                Map<Emotion, Map<String, Double>> normalized = new java.util.HashMap<>();
                raw.forEach((emotion, weights) -> {
                        Map<String, Double> byKey = new java.util.HashMap<>();
                        weights.forEach((genre, weight) -> byKey.merge(normalizeGenre(genre), weight, Math::max));
                        normalized.put(emotion, Map.copyOf(byKey));
                });
                return Map.copyOf(normalized);
        }

        // =========================================================================
        // Adaptive Feedback Overlay (mutable, in-memory)
        // =========================================================================
        // Stores per-emotion per-genre weight adjustments from user feedback.
        // These are ADDED to the base static weights during scoring.
        // Key: Emotion → (genre → cumulative adjustment)
        private static final ConcurrentHashMap<Emotion, ConcurrentHashMap<String, Double>> WEIGHT_ADJUSTMENTS =
                new ConcurrentHashMap<>();

        /**
         * Update the weight for a specific genre under a specific emotion based on
         * user feedback. Positive feedback increases the weight by +0.05, negative
         * decreases it by -0.05. The effective weight is capped at [0.0, 1.0].
         *
         * @param emotion    the emotion context
         * @param genre      the Spotify genre tag (will be lowercased)
         * @param isPositive true = LIKED, false = DISLIKED
         */
        public static void updateMatrixWeightOnFeedback(Emotion emotion, String genre, boolean isPositive) {
                String normalizedGenre = normalizeGenre(genre);
                double delta = isPositive ? 0.05 : -0.05;

                WEIGHT_ADJUSTMENTS
                        .computeIfAbsent(emotion, e -> new ConcurrentHashMap<>())
                        .merge(normalizedGenre, delta, (oldVal, newVal) -> {
                                // Get the base weight to calculate effective bounds
                                Map<String, Double> baseWeights = SPOTIFY_GENRE_WEIGHTS.getOrDefault(emotion, Map.of());
                                double baseWeight = baseSpotifyWeight(baseWeights, normalizedGenre);
                                double effective = baseWeight + oldVal + newVal;
                                // Clamp the adjustment so effective weight stays in [0.0, 1.0]
                                double clampedEffective = Math.max(0.0, Math.min(1.0, effective));
                                return clampedEffective - baseWeight;
                        });
        }

        /**
         * Clears all accumulated feedback weight adjustments. Package-private —
         * intended for test isolation so the static overlay does not leak between
         * unit tests. Not part of the production API.
         */
        static void resetFeedbackAdjustments() {
                WEIGHT_ADJUSTMENTS.clear();
        }

        /**
         * Per-user personal adjustment for a genre under an emotion.
         * Key format: "EMOTION:genre". Returns 0.0 when absent or the map is null.
         */
        private static double personalAdj(Map<String, Double> personalAdjustments, Emotion emotion, String genreKey) {
                if (personalAdjustments == null || personalAdjustments.isEmpty()) return 0.0;
                Double adj = personalAdjustments.get(emotion.name() + ":" + genreKey);
                return adj != null ? adj : 0.0;
        }

        /**
         * Static base weight for a genre: exact matrix key first, otherwise the
         * best substring match ("deep house" resolves via "house"). Used by both
         * scoring and the feedback clamp so adjustments always accumulate against
         * the same base the genre actually scores from.
         */
        private static double baseSpotifyWeight(Map<String, Double> baseWeights, String normalizedGenre) {
                Double exact = baseWeights.get(normalizedGenre);
                if (exact != null) return exact;
                double best = 0.0;
                for (Map.Entry<String, Double> entry : baseWeights.entrySet()) {
                        if (normalizedGenre.contains(entry.getKey())) {
                                best = Math.max(best, entry.getValue());
                        }
                }
                return best;
        }

        /** Cumulative global feedback adjustment for a genre under an emotion (0.0 when absent). */
        private static double adjustmentFor(Emotion emotion, String genre) {
                ConcurrentHashMap<String, Double> adjustments = WEIGHT_ADJUSTMENTS.get(emotion);
                if (adjustments == null) return 0.0;
                return adjustments.getOrDefault(genre, 0.0);
        }

        // =========================================================================
        // Public API
        // =========================================================================

        /**
         * Score a TMDB movie candidate based on its genre IDs and the target emotion.
         *
         * @param emotion    detected emotion
         * @param confidence CNN confidence (0.0 to 1.0)
         * @param genreIds   list of TMDB genre IDs on this movie
         * @return score in [0.0, 1.0]
         */
        public static double scoreTmdb(Emotion emotion, double confidence, List<Integer> genreIds) {
                return scoreTmdb(emotion, confidence, genreIds, Map.of());
        }

        public static double scoreTmdb(Emotion emotion, double confidence, List<Integer> genreIds,
                        Map<String, Double> personalAdjustments) {
                if (genreIds == null || genreIds.isEmpty())
                        return 0.0;

                Map<Integer, Double> emotionWeights = TMDB_GENRE_WEIGHTS.getOrDefault(emotion, Map.of());

                // Average over all listed genres: a movie is only as on-mood as its
                // whole genre profile. Taking the max instead would let any blockbuster
                // carrying a secondary Drama tag tie with an actual drama.
                double sum = 0.0;
                for (Integer genreId : genreIds) {
                        double emotionWeight = emotionWeights.getOrDefault(genreId, 0.0);
                        emotionWeight = Math.max(0.0, Math.min(1.0,
                                        emotionWeight + personalAdj(personalAdjustments, emotion, String.valueOf(genreId))));
                        double neutralWeight = TMDB_NEUTRAL_WEIGHTS.getOrDefault(genreId, 0.0);
                        sum += confidence * emotionWeight + (1.0 - confidence) * neutralWeight;
                }

                return Math.min(sum / genreIds.size(), 1.0);
        }

        /**
         * Score a Spotify track candidate based on its artist's genre tags and the
         * target emotion.
         * Uses substring matching: a Spotify micro-genre like "atlanta trap" will match
         * the matrix key "trap", and "melodic rap" will match "rap".
         *
         * @param emotion      detected emotion
         * @param confidence   CNN confidence (0.0 to 1.0)
         * @param artistGenres list of Spotify genre strings on the artist
         * @return score in [0.0, 1.0]
         */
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
                        String normalizedGenre = normalizeGenre(genre);

                        // Resolve the base weight first (exact key, else substring scan),
                        // THEN apply the genre's own feedback adjustment on top — an
                        // adjustment on an unmapped genre must never replace its
                        // substring-resolved base with the bare adjustment value.
                        double emotionWeight;
                        Double exactBase = emotionWeights.get(normalizedGenre);
                        if (exactBase != null) {
                                emotionWeight = Math.max(0.0, Math.min(1.0,
                                                exactBase + adjustmentFor(emotion, normalizedGenre)));
                        } else {
                                double resolved = 0.0;
                                for (Map.Entry<String, Double> entry : emotionWeights.entrySet()) {
                                        if (normalizedGenre.contains(entry.getKey())) {
                                                double effectiveEntry = Math.max(0.0, Math.min(1.0,
                                                                entry.getValue() + adjustmentFor(emotion, entry.getKey())));
                                                resolved = Math.max(resolved, effectiveEntry);
                                        }
                                }
                                emotionWeight = Math.max(0.0, Math.min(1.0,
                                                resolved + adjustmentFor(emotion, normalizedGenre)));
                        }
                        // Per-user personal overlay on the resolved emotion weight (single clamp),
                        // mirroring scoreTmdb so the substring scan is never short-circuited.
                        emotionWeight = Math.max(0.0, Math.min(1.0,
                                        emotionWeight + personalAdj(personalAdjustments, emotion, normalizedGenre)));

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
}
