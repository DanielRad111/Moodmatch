package com.moodmatch.entity;

import jakarta.persistence.*;
import lombok.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.moodmatch.enums.MoodStrategy;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;

@Entity
@Table(name = "user_preferences")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserPreference {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @ElementCollection
    @CollectionTable(name = "preferred_music_genres", joinColumns = @JoinColumn(name = "preference_id"))
    @Column(name = "genre")
    @Builder.Default
    private List<String> preferredMusicGenres = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "preferred_artists", joinColumns = @JoinColumn(name = "preference_id"))
    @Column(name = "artist")
    @Builder.Default
    private List<String> preferredArtists = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "preferred_movie_genres", joinColumns = @JoinColumn(name = "preference_id"))
    @Column(name = "genre")
    @Builder.Default
    private List<String> preferredMovieGenres = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "personal_genre_adjustments", joinColumns = @JoinColumn(name = "preference_id"))
    @MapKeyColumn(name = "emotion_genre_key")
    @Column(name = "adjustment")
    @Builder.Default
    private Map<String, Double> personalAdjustments = new HashMap<>();

    @Enumerated(EnumType.STRING)
    @Column(name = "mood_strategy", nullable = false)
    @Builder.Default
    private MoodStrategy moodStrategy = MoodStrategy.MATCHING; // Default to MATCHING strategy

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
