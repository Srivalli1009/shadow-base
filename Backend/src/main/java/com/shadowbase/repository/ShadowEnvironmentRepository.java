package com.shadowbase.repository;

import com.shadowbase.model.ShadowEnvironment;
import com.shadowbase.model.enums.EnvironmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ShadowEnvironmentRepository extends JpaRepository<ShadowEnvironment, Long> {
    List<ShadowEnvironment> findAllByOrderByCreatedAtDesc();
    Optional<ShadowEnvironment> findFirstByActiveTargetTrue();
    List<ShadowEnvironment> findByStatus(EnvironmentStatus status);
}
