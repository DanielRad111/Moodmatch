package com.moodmatch.service;

import com.moodmatch.dto.EmotionResponse;
import com.moodmatch.dto.RecommendationResponse;
import com.moodmatch.entity.EmotionRecord;
import com.moodmatch.entity.Recommendation;
import com.moodmatch.entity.MovieRecommendation;
import com.moodmatch.entity.MusicRecommendation;
import com.moodmatch.entity.User;
import com.moodmatch.enums.Emotion;
import com.moodmatch.enums.RecommendationType;
import com.moodmatch.repository.EmotionRecordRepository;
import com.moodmatch.repository.RecommendationRepository;
import com.moodmatch.repository.UserPreferenceRepository;
import com.moodmatch.repository.UserRepository;
import com.moodmatch.entity.UserPreference;
import com.moodmatch.enums.MoodStrategy;
import com.moodmatch.service.external.SpotifyService;
import com.moodmatch.service.external.TmdbService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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

    /**
     * Generate recommendations based on an emotion record.
     */
    @Transactional
    public List<RecommendationResponse> generateRecommendations(Long userId, Long emotionRecordId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found"));
        EmotionRecord emotionRecord = emotionRecordRepository.findById(emotionRecordId)
                .orElseThrow(() -> new EntityNotFoundException("Emotion record not found"));

        Emotion rawEmotion = emotionRecord.getEmotion();
        UserPreference prefs = userPreferenceRepository.findByUserId(userId).orElse(null);
        
        // Handle REGULATION mood strategy if present
        Emotion targetEmotion = rawEmotion;
        if (prefs != null && prefs.getMoodStrategy() == MoodStrategy.REGULATION) {
            targetEmotion = switch(rawEmotion) {
                case SAD, FEAR -> Emotion.HAPPY;
                case ANGRY, DISGUST -> Emotion.NEUTRAL;
                default -> rawEmotion;
            };
            log.info("MoodStrategy applied (REGULATION): Target emotion updated from {} to {}", rawEmotion.name(), targetEmotion.name());
        }

        List<Recommendation> recommendations = new ArrayList<>();

        // Get music recommendations
        List<Map<String, String>> musicRecs = spotifyService.getRecommendations(targetEmotion, prefs, 5);
        for (Map<String, String> rec : musicRecs) {
            Recommendation r = MusicRecommendation.builder()
                    .user(user)
                    .emotionRecord(emotionRecord)
                    .type(RecommendationType.MUSIC)
                    .externalId(rec.get("id"))
                    .title(rec.get("title"))
                    .artist(rec.get("artist"))
                    .thumbnailUrl(rec.get("thumbnail"))
                    .score(1.0)
                    .build();
            recommendations.add(recommendationRepository.save(r));
        }

        // Get movie recommendations
        List<Map<String, String>> movieRecs = tmdbService.getRecommendations(targetEmotion, prefs, 5);
        for (Map<String, String> rec : movieRecs) {
            Recommendation r = MovieRecommendation.builder()
                    .user(user)
                    .emotionRecord(emotionRecord)
                    .type(RecommendationType.MOVIE)
                    .externalId(rec.get("id"))
                    .title(rec.get("title"))
                    .director(rec.get("director"))
                    .thumbnailUrl(rec.get("thumbnail"))
                    .score(1.0)
                    .build();
            recommendations.add(recommendationRepository.save(r));
        }

        return recommendations.stream().map(this::toResponse).toList();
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
                .emotion(emotionResponse)
                .build();
    }
}
