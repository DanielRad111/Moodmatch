package com.moodmatch.service;

import com.moodmatch.enums.Emotion;

import java.util.Map;

/** Per-emotion target point in (valence, energy) space (circumplex model). */
public final class EmotionAudioTarget {

    public record Target(double valence, double energy) {}

    private static final Map<Emotion, Target> TARGETS = Map.of(
            Emotion.HAPPY, new Target(0.90, 0.75),
            Emotion.SAD, new Target(0.20, 0.25),
            Emotion.ANGRY, new Target(0.25, 0.90),
            Emotion.FEAR, new Target(0.30, 0.70),
            Emotion.DISGUST, new Target(0.20, 0.60),
            Emotion.SURPRISE, new Target(0.60, 0.80),
            Emotion.NEUTRAL, new Target(0.50, 0.45));

    private EmotionAudioTarget() {}

    public static Target forEmotion(Emotion emotion) {
        return TARGETS.getOrDefault(emotion, TARGETS.get(Emotion.NEUTRAL));
    }
}
