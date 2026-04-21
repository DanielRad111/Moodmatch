package com.moodmatch.repository;

import com.moodmatch.entity.Recommendation;
import com.moodmatch.enums.RecommendationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RecommendationRepository extends JpaRepository<Recommendation, Long> {
    Page<Recommendation> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    Page<Recommendation> findByUserIdAndTypeOrderByCreatedAtDesc(Long userId, RecommendationType type,
            Pageable pageable);

    Page<Recommendation> findByEmotionRecordIdOrderByScoreDesc(Long emotionRecordId, Pageable pageable);
}
