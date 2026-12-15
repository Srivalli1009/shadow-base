package com.shadowbase.repository;

import com.shadowbase.model.DatabaseBranch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DatabaseBranchRepository extends JpaRepository<DatabaseBranch, Long> {
    List<DatabaseBranch> findAllByOrderByCreatedAtDesc();
    List<DatabaseBranch> findBySourceDbKeyOrderByCreatedAtDesc(String sourceDbKey);
}
