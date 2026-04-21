package com.moodmatch.repository;

import com.moodmatch.entity.EmotionRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface EmotionRecordRepository extends JpaRepository<EmotionRecord, Long> {
    Page<EmotionRecord> findByUserIdOrderByTimestampDesc(Long userId, Pageable pageable);
}
