package com.moodmatch.service;

import com.moodmatch.dto.EmotionResponse;
import com.moodmatch.entity.EmotionRecord;
import com.moodmatch.entity.User;
import com.moodmatch.enums.Emotion;
import com.moodmatch.repository.EmotionRecordRepository;
import com.moodmatch.repository.UserRepository;
import com.moodmatch.service.external.AiServiceClient;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmotionService {

    private final AiServiceClient aiServiceClient;
    private final EmotionRecordRepository emotionRecordRepository;
    private final UserRepository userRepository;

    /**
     * Process an image: send to AI service, persist the result, and return
     * response.
     */
    @Transactional
    public EmotionResponse recognizeEmotion(Long userId, MultipartFile file) throws IOException {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found"));

        // Call AI service
        Map<String, Object> result = aiServiceClient.recognizeEmotion(file);
        Emotion emotion = (Emotion) result.get("emotion");
        Double confidence = (Double) result.get("confidence");

        log.info("Recognized emotion: {} (confidence: {}) for user: {}", emotion, confidence, userId);

        // Persist record
        EmotionRecord record = EmotionRecord.builder()
                .user(user)
                .emotion(emotion)
                .confidence(confidence)
                .build();
        record = emotionRecordRepository.save(record);

        return EmotionResponse.builder()
                .id(record.getId())
                .emotion(record.getEmotion())
                .confidence(record.getConfidence())
                .timestamp(record.getTimestamp())
                .build();
    }

    /**
     * Record a manually selected emotion without calling the AI service.
     * Stores the emotion with a confidence of 100.0 (explicit user choice).
     */
    @Transactional
    public EmotionResponse recordManualEmotion(Long userId, Emotion emotion) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found"));

        log.info("Recording manual emotion: {} for user: {}", emotion, userId);

        EmotionRecord record = EmotionRecord.builder()
                .user(user)
                .emotion(emotion)
                .confidence(100.0)
                .build();
        record = emotionRecordRepository.save(record);

        return EmotionResponse.builder()
                .id(record.getId())
                .emotion(record.getEmotion())
                .confidence(record.getConfidence())
                .timestamp(record.getTimestamp())
                .build();
    }

    /**
     * Get paginated emotion history for a user.
     */
    @Transactional(readOnly = true)
    public Page<EmotionResponse> getHistory(Long userId, Pageable pageable) {
        return emotionRecordRepository.findByUserIdOrderByTimestampDesc(userId, pageable)
                .map(record -> EmotionResponse.builder()
                        .id(record.getId())
                        .emotion(record.getEmotion())
                        .confidence(record.getConfidence())
                        .timestamp(record.getTimestamp())
                        .build());
    }
}
