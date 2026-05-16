package com.moodmatch.dto;

import com.moodmatch.enums.RecommendationFeedback;
import com.moodmatch.enums.RecommendationType;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RecommendationResponse {
    private Long id;
    private RecommendationType type;
    private String externalId;
    private String title;
    private String artist;
    private String director;
    private String thumbnailUrl;
    private Double score;
    private RecommendationFeedback feedback;
    private EmotionResponse emotion;
}
