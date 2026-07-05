package com.moodmatch.service;

import com.moodmatch.enums.Emotion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Unit tests for {@link EmotionContentMatrix} — the core scoring engine.
 *
 * <p>Covers the confidence-blending formula
 * {@code effectiveWeight = confidence·emotionWeight + (1−confidence)·neutralWeight},
 * substring genre matching, and the adaptive feedback overlay.
 */
class EmotionContentMatrixTest {

    private static final double TOL = 1e-9;

    @BeforeEach
    void clearFeedbackOverlay() {
        // The feedback overlay is static global state; reset it so tests are isolated.
        EmotionContentMatrix.resetFeedbackAdjustments();
    }

    @Nested
    @DisplayName("scoreTmdb")
    class ScoreTmdb {

        @Test
        @DisplayName("perfect emotion-genre match at full confidence scores 1.0")
        void perfectMatch() {
            // HAPPY → Comedy (35) has weight 1.00
            double score = EmotionContentMatrix.scoreTmdb(Emotion.HAPPY, 1.0, List.of(35));
            assertThat(score).isCloseTo(1.0, within(TOL));
        }

        @Test
        @DisplayName("null or empty genre list scores 0.0")
        void nullOrEmpty() {
            assertThat(EmotionContentMatrix.scoreTmdb(Emotion.HAPPY, 1.0, null)).isZero();
            assertThat(EmotionContentMatrix.scoreTmdb(Emotion.HAPPY, 1.0, List.of())).isZero();
        }

        @Test
        @DisplayName("genre unmapped for both emotion and neutral scores 0.0")
        void unmappedGenre() {
            // 99999 is not a real TMDB genre id in any matrix
            double score = EmotionContentMatrix.scoreTmdb(Emotion.HAPPY, 1.0, List.of(99999));
            assertThat(score).isZero();
        }

        @Test
        @DisplayName("low confidence blends toward the neutral weight")
        void lowConfidenceDriftsToNeutral() {
            // Documentary (99): HAPPY weight = 0 (unmapped), NEUTRAL weight = 1.00.
            // At confidence 0.0 the score is pure neutral; at 1.0 it is pure emotion.
            double atZero = EmotionContentMatrix.scoreTmdb(Emotion.HAPPY, 0.0, List.of(99));
            double atOne = EmotionContentMatrix.scoreTmdb(Emotion.HAPPY, 1.0, List.of(99));

            assertThat(atZero).isCloseTo(1.0, within(TOL)); // neutral weight dominates
            assertThat(atOne).isCloseTo(0.0, within(TOL));   // emotion weight is 0
        }

        @Test
        @DisplayName("takes the best-scoring genre when several are present")
        void picksBestGenre() {
            // HAPPY: Comedy(35)=1.00, Drama(18)=0.15 → best is 1.00
            double score = EmotionContentMatrix.scoreTmdb(Emotion.HAPPY, 1.0, List.of(18, 35));
            assertThat(score).isCloseTo(1.0, within(TOL));
        }
    }

    @Nested
    @DisplayName("scoreSpotify")
    class ScoreSpotify {

        @Test
        @DisplayName("exact genre match at full confidence scores the base weight")
        void exactMatch() {
            // ANGRY → "metal" = 1.00
            double score = EmotionContentMatrix.scoreSpotify(Emotion.ANGRY, 1.0, List.of("metal"));
            assertThat(score).isCloseTo(1.0, within(TOL));
        }

        @Test
        @DisplayName("matches a matrix key as a substring of a micro-genre")
        void substringMatch() {
            // "southern hip hop" contains the matrix key "hip hop" (ANGRY = 0.65)
            double score = EmotionContentMatrix.scoreSpotify(Emotion.ANGRY, 1.0, List.of("southern hip hop"));
            assertThat(score).isCloseTo(0.65, within(TOL));
        }

        @Test
        @DisplayName("matching is case-insensitive")
        void caseInsensitive() {
            double score = EmotionContentMatrix.scoreSpotify(Emotion.HAPPY, 1.0, List.of("POP"));
            assertThat(score).isCloseTo(1.0, within(TOL));
        }

        @Test
        @DisplayName("null or empty artist genres fall back to confidence * 0.3")
        void emptyFallback() {
            assertThat(EmotionContentMatrix.scoreSpotify(Emotion.HAPPY, 0.5, null))
                    .isCloseTo(0.15, within(TOL));
            assertThat(EmotionContentMatrix.scoreSpotify(Emotion.HAPPY, 0.5, List.of()))
                    .isCloseTo(0.15, within(TOL));
        }
    }

    @Nested
    @DisplayName("updateMatrixWeightOnFeedback")
    class Feedback {

        @Test
        @DisplayName("positive feedback raises the effective genre weight")
        void positiveRaises() {
            // HAPPY → "soul" base weight = 0.65
            double before = EmotionContentMatrix.scoreSpotify(Emotion.HAPPY, 1.0, List.of("soul"));
            assertThat(before).isCloseTo(0.65, within(TOL));

            EmotionContentMatrix.updateMatrixWeightOnFeedback(Emotion.HAPPY, "soul", true);

            double after = EmotionContentMatrix.scoreSpotify(Emotion.HAPPY, 1.0, List.of("soul"));
            assertThat(after).isCloseTo(0.70, within(1e-6));
        }

        @Test
        @DisplayName("negative feedback lowers the effective genre weight")
        void negativeLowers() {
            EmotionContentMatrix.updateMatrixWeightOnFeedback(Emotion.HAPPY, "soul", false);

            double after = EmotionContentMatrix.scoreSpotify(Emotion.HAPPY, 1.0, List.of("soul"));
            assertThat(after).isCloseTo(0.60, within(1e-6));
        }

        @Test
        @DisplayName("repeated positive feedback is clamped at 1.0")
        void clampedAtOne() {
            // "pop" base weight = 1.00 already; positive feedback must not exceed 1.0
            for (int i = 0; i < 10; i++) {
                EmotionContentMatrix.updateMatrixWeightOnFeedback(Emotion.HAPPY, "pop", true);
            }
            double score = EmotionContentMatrix.scoreSpotify(Emotion.HAPPY, 1.0, List.of("pop"));
            assertThat(score).isCloseTo(1.0, within(TOL));
        }

        @Test
        @DisplayName("repeated negative feedback is clamped at 0.0")
        void clampedAtZero() {
            for (int i = 0; i < 30; i++) {
                EmotionContentMatrix.updateMatrixWeightOnFeedback(Emotion.HAPPY, "soul", false);
            }
            double score = EmotionContentMatrix.scoreSpotify(Emotion.HAPPY, 1.0, List.of("soul"));
            assertThat(score).isCloseTo(0.0, within(TOL));
        }
    }

    @Nested
    @DisplayName("personal adjustments")
    class PersonalAdjustments {

        @Test
        @DisplayName("personal LIKE raises the effective Spotify weight")
        void personalRaisesSpotify() {
            // "soul" base under HAPPY is 0.65; +0.20 personal -> 0.85
            Map<String, Double> personal = Map.of("HAPPY:soul", 0.20);
            double score = EmotionContentMatrix.scoreSpotify(
                    Emotion.HAPPY, 1.0, List.of("soul"), personal);
            assertThat(score).isCloseTo(0.85, within(1e-6));
        }

        @Test
        @DisplayName("personal DISLIKE lowers the effective Spotify weight")
        void personalLowersSpotify() {
            // "soul" base under HAPPY is 0.65; -0.20 personal -> 0.45
            Map<String, Double> personal = Map.of("HAPPY:soul", -0.20);
            double score = EmotionContentMatrix.scoreSpotify(
                    Emotion.HAPPY, 1.0, List.of("soul"), personal);
            assertThat(score).isCloseTo(0.45, within(1e-6));
        }

        @Test
        @DisplayName("personal DISLIKE counteracts a saturated global LIKE")
        void personalCounteractsGlobalCrowd() {
            for (int i = 0; i < 20; i++) {
                EmotionContentMatrix.updateMatrixWeightOnFeedback(Emotion.HAPPY, "soul", true);
            }
            double crowdOnly = EmotionContentMatrix.scoreSpotify(Emotion.HAPPY, 1.0, List.of("soul"));
            assertThat(crowdOnly).isCloseTo(1.0, within(1e-6));

            Map<String, Double> personal = Map.of("HAPPY:soul", -0.30);
            double withPersonal = EmotionContentMatrix.scoreSpotify(
                    Emotion.HAPPY, 1.0, List.of("soul"), personal);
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
        @DisplayName("personal adjustment applies to a substring-resolved genre (does not suppress the base weight)")
        void personalAppliesToSubstringResolvedGenre() {
            // "southern hip hop" is not an exact matrix key but resolves via substring to
            // "hip hop" (ANGRY = 0.65). A personal LIKE must RAISE it (0.65 + 0.20 = 0.85),
            // not collapse it by skipping the substring scan.
            Map<String, Double> personal = Map.of("ANGRY:southern hip hop", 0.20);
            double score = EmotionContentMatrix.scoreSpotify(
                    Emotion.ANGRY, 1.0, List.of("southern hip hop"), personal);
            assertThat(score).isCloseTo(0.85, within(1e-6));
        }

        @Test
        @DisplayName("personal adjustment applies to TMDB emotion weight")
        void personalAdjustsTmdb() {
            Map<String, Double> personal = Map.of("HAPPY:35", -0.40);
            double score = EmotionContentMatrix.scoreTmdb(
                    Emotion.HAPPY, 1.0, List.of(35), personal);
            assertThat(score).isCloseTo(0.60, within(1e-6));
        }
    }
}
