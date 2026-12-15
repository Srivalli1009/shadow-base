package com.shadowbase.repository;

import com.shadowbase.model.MigrationExecution;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MigrationExecutionRepository extends JpaRepository<MigrationExecution, Long> {
    List<MigrationExecution> findAllByOrderByExecutedAtDesc();
    List<MigrationExecution> findByEnvironmentIdOrderByExecutedAtDesc(Long environmentId);
}
