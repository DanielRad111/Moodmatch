package com.moodmatch.service;

import com.moodmatch.dto.EmotionResponse;
import com.moodmatch.dto.RecommendationResponse;
import com.moodmatch.entity.EmotionRecord;
import com.moodmatch.entity.Recommendation;
import com.moodmatch.entity.MovieRecommendation;
import com.moodmatch.entity.MusicRecommendation;
import com.moodmatch.entity.Track;
import com.moodmatch.entity.User;
import com.moodmatch.enums.Emotion;
import com.moodmatch.enums.RecommendationFeedback;
import com.moodmatch.enums.RecommendationType;
import com.moodmatch.repository.EmotionRecordRepository;
import com.moodmatch.repository.RecommendationRepository;
import com.moodmatch.repository.TrackRepository;
import com.moodmatch.repository.UserPreferenceRepository;
import com.moodmatch.repository.UserRepository;
import com.moodmatch.entity.UserPreference;
import com.moodmatch.enums.MoodStrategy;
import com.moodmatch.service.external.SpotifyService;
import com.moodmatch.service.external.TmdbService;
import com.moodmatch.service.external.TrackLibraryService;

import java.time.LocalDateTime;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class RecommendationService {

    private final RecommendationRepository recommendationRepository;
    private final EmotionRecordRepository emotionRecordRepository;
    private final UserRepository userRepository;
    private final UserPreferenceRepository userPreferenceRepository;
    private final SpotifyService spotifyService;
    private final TmdbService tmdbService;
    private final TrackLibraryService trackLibraryService;
    private final TrackRepository trackRepository;

    /**
     * Generate recommendations with hybrid scoring:
     * 50% emotion + 30% feedback + 20% user preferences
     */
    @Transactional
    public List<RecommendationResponse> generateRecommendations(Long userId, Long emotionRecordId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found"));
        EmotionRecord emotionRecord = emotionRecordRepository.findById(emotionRecordId)
                .orElseThrow(() -> new EntityNotFoundException("Emotion record not found"));

        Emotion rawEmotion = emotionRecord.getEmotion();
        // Normalise confidence to 0.0–1.0 (stored as % in DB)
        double confidence = (emotionRecord.getConfidence() != null)
                ? Math.min(emotionRecord.getConfidence() / 100.0, 1.0) : 0.5;
        UserPreference prefs = userPreferenceRepository.findByUserId(userId).orElse(null);

        // Handle REGULATION mood strategy
        Emotion targetEmotion = rawEmotion;
        if (prefs != null && prefs.getMoodStrategy() == MoodStrategy.REGULATION) {
            targetEmotion = switch(rawEmotion) {
                case SAD, FEAR -> Emotion.HAPPY;
                case ANGRY, DISGUST -> Emotion.NEUTRAL;
                default -> rawEmotion;
            };
            log.info("MoodStrategy REGULATION: {} -> {} (confidence={})", rawEmotion.name(), targetEmotion.name(), confidence);
        }

        // Fetch recent history for anti-fatigue filtering (3-minute window)
        LocalDateTime fatigueWindow = LocalDateTime.now().minusMinutes(3);
        List<String> recentExternalIds = recommendationRepository
                .findByUserIdAndCreatedAtAfterOrderByCreatedAtDesc(userId, fatigueWindow, PageRequest.of(0, 50))
                .stream()
                .map(Recommendation::getExternalId)
                .toList();

        List<Recommendation> recommendations = new ArrayList<>();

        // ====== MUSIC RECOMMENDATIONS ======
        // Fetch a larger pool (20) so the diversity filter has enough candidates to work with.
        List<Map<String, String>> musicCandidates = trackLibraryService.getRecommendations(targetEmotion, confidence, prefs, 20, recentExternalIds);

        // Score all candidates in memory (not persisted yet)
        musicCandidates.sort(Comparator.comparingDouble(
                rec -> -computeHybridScore(userId, rec, prefs, RecommendationType.MUSIC)
        ));

        // Greedy diversity filter: max 1 track per artist in the final Top 5
        Set<String> seenArtists = new HashSet<>();
        List<Map<String, String>> diverseMusicRecs = new ArrayList<>();
        for (Map<String, String> rec : musicCandidates) {
            if (diverseMusicRecs.size() >= 5) break;
            String artist = rec.getOrDefault("artist", "").toLowerCase().trim();
            if (!artist.isEmpty() && seenArtists.add(artist)) {
                diverseMusicRecs.add(rec);
            }
        }
        // Fallback: if the artist-diverse pool was exhausted before reaching 5, allow duplicates
        if (diverseMusicRecs.size() < 5) {
            log.warn("Music diversity pool exhausted at {} items — filling remainder with duplicates", diverseMusicRecs.size());
            for (Map<String, String> rec : musicCandidates) {
                if (diverseMusicRecs.size() >= 5) break;
                if (!diverseMusicRecs.contains(rec)) {
                    diverseMusicRecs.add(rec);
                }
            }
        }

        // Persist only the final diverse 5
        for (Map<String, String> rec : diverseMusicRecs) {
            double hybridScore = computeHybridScore(userId, rec, prefs, RecommendationType.MUSIC);
            Recommendation r = MusicRecommendation.builder()
                    .user(user)
                    .emotionRecord(emotionRecord)
                    .type(RecommendationType.MUSIC)
                    .externalId(rec.get("id"))
                    .title(rec.get("title"))
                    .artist(rec.get("artist"))
                    .genre(rec.get("genre")) // Source genre tag for adaptive feedback
                    .thumbnailUrl(rec.get("thumbnail"))
                    .score(hybridScore)
                    .build();
            recommendations.add(recommendationRepository.save(r));
        }

        // Thumbnail enrichment: one batched catalog call for displayed tracks
        // missing art; cache the result onto the Track row so it is fetched once.
        List<Recommendation> musicNeedingArt = recommendations.stream()
                .filter(r -> r instanceof MusicRecommendation)
                .filter(r -> r.getThumbnailUrl() == null || r.getThumbnailUrl().isEmpty())
                .filter(r -> r.getExternalId() != null)
                .toList();
        if (!musicNeedingArt.isEmpty()) {
            List<String> ids = musicNeedingArt.stream().map(Recommendation::getExternalId).toList();
            Map<String, String> art = spotifyService.fetchThumbnails(ids);
            for (Recommendation r : musicNeedingArt) {
                String url = art.get(r.getExternalId());
                if (url == null || url.isEmpty()) continue;
                r.setThumbnailUrl(url);
                recommendationRepository.save(r);
                trackRepository.findByTrackId(r.getExternalId()).ifPresent(tr -> {
                    tr.setThumbnailUrl(url);
                    trackRepository.save(tr);
                });
            }
        }

        // ====== MOVIE RECOMMENDATIONS ======
        List<Map<String, String>> movieRecs = tmdbService.getRecommendations(targetEmotion, confidence, prefs, 5, recentExternalIds);
        for (Map<String, String> rec : movieRecs) {
            double hybridScore = computeHybridScore(
                    userId, rec, prefs, RecommendationType.MOVIE
            );

            Recommendation r = MovieRecommendation.builder()
                    .user(user)
                    .emotionRecord(emotionRecord)
                    .type(RecommendationType.MOVIE)
                    .externalId(rec.get("id"))
                    .title(rec.get("title"))
                    .director(rec.get("director"))
                    .thumbnailUrl(rec.get("thumbnail"))
                    .score(hybridScore)
                    .build();
            recommendations.add(recommendationRepository.save(r));
        }

        // Sort by hybrid score descending so the best recommendations appear first
        recommendations.sort(Comparator.comparingDouble(Recommendation::getScore).reversed());

        return recommendations.stream().map(this::toResponse).toList();
    }

    /**
     * Compute the hybrid recommendation score:
     * finalScore = 0.40 × emotionScore + 0.30 × feedbackScore + 0.30 × preferenceScore
     *            + VIP_ARTIST_BONUS (if preferred) + noise
     */
    private static final double VIP_ARTIST_BONUS = 0.50;

    private double computeHybridScore(Long userId, Map<String, String> rec, UserPreference prefs, RecommendationType type) {
        // --- Emotion Score (40%) — comes directly from EmotionContentMatrix ---
        double emotionScore = 0.5; // neutral default
        String rawScore = rec.get("score");
        if (rawScore != null) {
            try { emotionScore = Double.parseDouble(rawScore); } catch (NumberFormatException ignored) {}
        }

        // --- Feedback Score (30%) ---
        double feedbackScore = computeFeedbackScore(userId, rec, type);

        // --- Preference Score (30%) ---
        double preferenceScore = computePreferenceScore(rec, prefs, type);

        // --- VIP Artist Bonus ---
        // Flat additive boost for preferred artist tracks so they can compete
        // with perfect-emotion generic tracks. The greedy diversity filter
        // (max 1 track per artist) prevents this from causing domination.
        String source = rec.getOrDefault("source", "MOOD");
        double vipBonus = source.equals("COMFORT") ? VIP_ARTIST_BONUS : 0.0;

        // Small random noise breaks deterministic clustering of equal-scored items on every call
        double finalScore = 0.40 * emotionScore + 0.30 * feedbackScore + 0.30 * preferenceScore + vipBonus + (Math.random() * 0.01);
        finalScore = Math.min(finalScore, 1.0); // Cap at 1.0

        log.debug("Hybrid Score for '{}': emotion={}, feedback={}, preference={}, vip={} => FINAL={}",
                rec.get("title"), emotionScore, feedbackScore, preferenceScore, vipBonus, finalScore);

        return Math.round(finalScore * 100.0) / 100.0; // Round to 2 decimal places
    }

    /**
     * Feedback score based on historical likes/dislikes for the same artist.
     * No data = 0.5 (neutral). Mostly liked = up to 1.0. Mostly disliked = down to 0.0.
     */
    private double computeFeedbackScore(Long userId, Map<String, String> rec, RecommendationType type) {
        if (type == RecommendationType.MUSIC) {
            String artist = rec.get("artist");
            if (artist != null && !artist.isEmpty()) {
                long liked = recommendationRepository.countMusicFeedbackByArtist(userId, artist, RecommendationFeedback.LIKED);
                long disliked = recommendationRepository.countMusicFeedbackByArtist(userId, artist, RecommendationFeedback.DISLIKED);
                long total = liked + disliked;
                if (total > 0) {
                    return (double) liked / total;
                }
            }
        } else {
            // For movies, use general type-level feedback as a baseline
            long liked = recommendationRepository.countFeedbackByType(userId, type, RecommendationFeedback.LIKED);
            long disliked = recommendationRepository.countFeedbackByType(userId, type, RecommendationFeedback.DISLIKED);
            long total = liked + disliked;
            if (total > 0) {
                return (double) liked / total;
            }
        }
        return 0.5; // Neutral — no feedback data
    }

    /**
     * Preference score: 1.0 if the item matches user preferences, 0.0 otherwise.
     */
    private double computePreferenceScore(Map<String, String> rec, UserPreference prefs, RecommendationType type) {
        if (prefs == null) return 0.0;

        String source = rec.getOrDefault("source", "MOOD");
        if (source.equals("COMFORT")) {
            return 1.0; // By definition, comfort items are from user preferences
        }

        if (type == RecommendationType.MUSIC) {
            String artist = rec.get("artist");
            List<String> preferredArtists = prefs.getPreferredArtists();
            if (artist != null && preferredArtists != null) {
                for (String pref : preferredArtists) {
                    if (artist.equalsIgnoreCase(pref)) return 1.0;
                }
            }
        }

        return 0.0;
    }

    /**
     * Submit user feedback (LIKED/DISLIKED) for a recommendation.
     */
    @Transactional
    public RecommendationResponse submitFeedback(Long userId, Long recommendationId, RecommendationFeedback feedback) {
        Recommendation rec = recommendationRepository.findById(recommendationId)
                .orElseThrow(() -> new EntityNotFoundException("Recommendation not found"));

        if (!rec.getUser().getId().equals(userId)) {
            throw new IllegalArgumentException("Recommendation does not belong to this user");
        }

        rec.setFeedback(feedback);
        recommendationRepository.save(rec);

        log.info("User {} gave {} feedback to recommendation {} ('{}')",
                userId, feedback, recommendationId, rec.getTitle());

        // ── Adaptive Feedback Loop ──────────────────────────────────────
        // Update the EmotionContentMatrix weights based on user feedback.
        // Only applies to music recommendations that have genre + emotion data.
        if (rec instanceof MusicRecommendation musicRec
                && musicRec.getGenre() != null
                && rec.getEmotionRecord() != null) {
            Emotion emotion = rec.getEmotionRecord().getEmotion();
            boolean isPositive = (feedback == RecommendationFeedback.LIKED);
            EmotionContentMatrix.updateMatrixWeightOnFeedback(emotion, musicRec.getGenre(), isPositive);
            log.info("Adaptive feedback: {} weight for genre '{}' under emotion {} by {}",
                    isPositive ? "Increased" : "Decreased",
                    musicRec.getGenre(), emotion, isPositive ? "+0.05" : "-0.05");

            // ── Personal per-user overlay ───────────────────────────────────
            // Persisted on top of the global crowd overlay so an individual's
            // preference can override the majority. Key: "EMOTION:genre".
            UserPreference prefs = userPreferenceRepository.findByUserId(userId)
                    .orElseGet(() -> UserPreference.builder().user(rec.getUser()).build());
            String personalKey = emotion.name() + ":" + EmotionContentMatrix.normalizeGenre(musicRec.getGenre());
            double personalDelta = isPositive ? 0.05 : -0.05;
            double updated = prefs.getPersonalAdjustments().getOrDefault(personalKey, 0.0) + personalDelta;
            updated = Math.max(-1.0, Math.min(1.0, updated)); // clamp stored cumulative value
            prefs.getPersonalAdjustments().put(personalKey, updated);
            userPreferenceRepository.save(prefs);
            log.info("Personal adjustment: {} -> {} for user {}", personalKey, updated, userId);
        }

        return toResponse(rec);
    }

    /**
     * Get recommendation history for a user.
     */
    @Transactional(readOnly = true)
    public Page<RecommendationResponse> getHistory(Long userId, RecommendationType type, Pageable pageable) {
        Page<Recommendation> page;
        if (type != null) {
            page = recommendationRepository.findByUserIdAndTypeOrderByCreatedAtDesc(userId, type, pageable);
        } else {
            page = recommendationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
        }
        return page.map(this::toResponse);
    }

    private RecommendationResponse toResponse(Recommendation rec) {
        EmotionResponse emotionResponse = null;
        if (rec.getEmotionRecord() != null) {
            emotionResponse = EmotionResponse.builder()
                    .id(rec.getEmotionRecord().getId())
                    .emotion(rec.getEmotionRecord().getEmotion())
                    .confidence(rec.getEmotionRecord().getConfidence())
                    .timestamp(rec.getEmotionRecord().getTimestamp())
                    .build();
        }

        String finalArtist = null;
        String finalDirector = null;
        if (rec instanceof MusicRecommendation m) {
            finalArtist = m.getArtist();
        } else if (rec instanceof MovieRecommendation m) {
            finalDirector = m.getDirector();
        }

        return RecommendationResponse.builder()
                .id(rec.getId())
                .type(rec.getType())
                .externalId(rec.getExternalId())
                .title(rec.getTitle())
                .artist(finalArtist)
                .director(finalDirector)
                .thumbnailUrl(rec.getThumbnailUrl())
                .score(rec.getScore())
                .feedback(rec.getFeedback())
                .emotion(emotionResponse)
                .build();
    }
}
