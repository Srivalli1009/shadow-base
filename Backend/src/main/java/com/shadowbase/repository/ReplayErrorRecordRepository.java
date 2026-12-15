package com.shadowbase.repository;

import com.shadowbase.model.ReplayErrorRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReplayErrorRecordRepository extends JpaRepository<ReplayErrorRecord, Long> {
    List<ReplayErrorRecord> findAllByOrderByOccurredAtDesc();
    List<ReplayErrorRecord> findTop100ByOrderByOccurredAtDesc();
}
