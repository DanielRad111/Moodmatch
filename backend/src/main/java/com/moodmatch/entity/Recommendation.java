package com.moodmatch.entity;

import com.moodmatch.enums.RecommendationType;
import com.moodmatch.enums.RecommendationFeedback;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

import lombok.experimental.SuperBuilder;

@Entity
@Table(name = "recommendations")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Inheritance(strategy = InheritanceType.JOINED)
public abstract class Recommendation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "emotion_record_id")
    private EmotionRecord emotionRecord;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RecommendationType type;

    @Column(name = "external_id")
    private String externalId; // Spotify track ID or TMDB movie ID

    @Column(nullable = false)
    private String title;


    @Column(name = "thumbnail_url")
    private String thumbnailUrl;

    private Double score; // recommendation relevance score

    @Enumerated(EnumType.STRING)
    @Column(name = "feedback")
    private RecommendationFeedback feedback;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
