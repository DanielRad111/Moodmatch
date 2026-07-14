package com.moodmatch.service;

import com.moodmatch.enums.Emotion;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class EmotionAudioTargetTest {

    @Test
    void everyEmotionHasATarget() {
        for (Emotion e : Emotion.values()) {
            assertThat(EmotionAudioTarget.forEmotion(e)).isNotNull();
        }
    }

    @Test
    void sadIsLowValenceLowEnergy() {
        EmotionAudioTarget.Target sad = EmotionAudioTarget.forEmotion(Emotion.SAD);
        assertThat(sad.valence()).isCloseTo(0.20, within(1e-9));
        assertThat(sad.energy()).isCloseTo(0.25, within(1e-9));
    }

    @Test
    void happyIsHighValence() {
        assertThat(EmotionAudioTarget.forEmotion(Emotion.HAPPY).valence()).isCloseTo(0.90, within(1e-9));
    }
}
