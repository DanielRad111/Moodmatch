package com.moodmatch.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class AudioMoodScorerTest {

    private final EmotionAudioTarget.Target sad = new EmotionAudioTarget.Target(0.20, 0.25);

    @Test
    void exactTargetScoresOne() {
        assertThat(AudioMoodScorer.audioScore(0.20, 0.25, sad)).isCloseTo(1.0, within(1e-9));
    }

    @Test
    void oppositeCornerScoresLow() {
        // track at (1.0,1.0) vs target (0.2,0.25): dist = sqrt(0.6*0.64 + 0.4*0.5625)=sqrt(0.609)=~0.780
        double score = AudioMoodScorer.audioScore(1.0, 1.0, sad);
        assertThat(score).isCloseTo(1 - 0.7804, within(1e-3));
        assertThat(score).isBetween(0.0, 1.0);
    }

    @Test
    void closerTrackScoresHigher() {
        double near = AudioMoodScorer.audioScore(0.25, 0.30, sad);
        double far = AudioMoodScorer.audioScore(0.70, 0.80, sad);
        assertThat(near).isGreaterThan(far);
    }

    @Test
    void combinedAppliesWeightsAndClamps() {
        assertThat(AudioMoodScorer.combined(1.0, 0.0)).isCloseTo(0.7, within(1e-9));
        assertThat(AudioMoodScorer.combined(0.0, 1.0)).isCloseTo(0.3, within(1e-9));
        assertThat(AudioMoodScorer.combined(1.0, 1.0)).isCloseTo(1.0, within(1e-9));
    }
}
