package com.shadowbase.repository;

import com.shadowbase.model.MigrationScript;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MigrationScriptRepository extends JpaRepository<MigrationScript, Long> {
    List<MigrationScript> findAllByOrderByUpdatedAtDesc();
    Optional<MigrationScript> findByNameIgnoreCase(String name);
}
