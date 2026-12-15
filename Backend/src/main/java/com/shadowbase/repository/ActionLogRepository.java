package com.shadowbase.repository;

import com.shadowbase.model.ActionLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ActionLogRepository extends JpaRepository<ActionLog, Long> {
    List<ActionLog> findTop100ByOrderByOccurredAtDesc();
}
