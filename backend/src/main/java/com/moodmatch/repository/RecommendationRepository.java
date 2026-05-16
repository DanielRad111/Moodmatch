package com.moodmatch.repository;

import com.moodmatch.entity.MusicRecommendation;
import com.moodmatch.entity.Recommendation;
import com.moodmatch.enums.RecommendationFeedback;
import com.moodmatch.enums.RecommendationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface RecommendationRepository extends JpaRepository<Recommendation, Long> {
    Page<Recommendation> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    // Time-windowed anti-fatigue: only filter recommendations newer than the cutoff
    Page<Recommendation> findByUserIdAndCreatedAtAfterOrderByCreatedAtDesc(Long userId, LocalDateTime cutoff, Pageable pageable);

    Page<Recommendation> findByUserIdAndTypeOrderByCreatedAtDesc(Long userId, RecommendationType type,
            Pageable pageable);

    Page<Recommendation> findByEmotionRecordIdOrderByScoreDesc(Long emotionRecordId, Pageable pageable);

    // Count how many times a user liked music by a specific artist
    @Query("SELECT COUNT(r) FROM MusicRecommendation r WHERE r.user.id = :userId AND r.artist = :artist AND r.feedback = :feedback")
    long countMusicFeedbackByArtist(@Param("userId") Long userId, @Param("artist") String artist, @Param("feedback") RecommendationFeedback feedback);

    // Count how many times a user liked/disliked movies with a specific title keyword (for genre-level feedback)
    @Query("SELECT COUNT(r) FROM Recommendation r WHERE r.user.id = :userId AND r.type = :type AND r.feedback = :feedback")
    long countFeedbackByType(@Param("userId") Long userId, @Param("type") RecommendationType type, @Param("feedback") RecommendationFeedback feedback);

    // Global historical cache: fetch recent unique music tracks across ALL users (for 429 fallback)
    @Query("SELECT r FROM MusicRecommendation r WHERE r.externalId IS NOT NULL ORDER BY r.createdAt DESC")
    List<MusicRecommendation> findRecentGlobalMusicRecommendations(Pageable pageable);
}
