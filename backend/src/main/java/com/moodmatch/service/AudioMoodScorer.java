package com.moodmatch.service;

/** In-house audio-feature mood scoring. */
public final class AudioMoodScorer {

    public static final double WV = 0.6; // valence weight (sad/happy axis, heavier)
    public static final double WE = 0.4; // energy weight

    private AudioMoodScorer() {}

    /** 1 - weighted Euclidean distance to the target, clamped to [0,1]. */
    public static double audioScore(double valence, double energy, EmotionAudioTarget.Target t) {
        double dv = valence - t.valence();
        double de = energy - t.energy();
        double dist = Math.sqrt(WV * dv * dv + WE * de * de);
        return Math.max(0.0, Math.min(1.0, 1.0 - dist));
    }

    /** Blend audio (primary) with the genre-matrix score. */
    public static double combined(double audioScore, double genreScore) {
        return Math.max(0.0, Math.min(1.0, 0.7 * audioScore + 0.3 * genreScore));
    }
}
