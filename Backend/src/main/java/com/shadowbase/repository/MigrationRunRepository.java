package com.shadowbase.repository;

import com.shadowbase.model.MigrationRun;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MigrationRunRepository extends JpaRepository<MigrationRun, Long> {
    List<MigrationRun> findAllByOrderByCreatedAtDesc();
}
