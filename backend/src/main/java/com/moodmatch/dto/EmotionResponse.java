package com.moodmatch.dto;

import com.moodmatch.enums.Emotion;
import lombok.*;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmotionResponse {
    private Long id;
    private Emotion emotion;
    private Double confidence;
    private LocalDateTime timestamp;
}
