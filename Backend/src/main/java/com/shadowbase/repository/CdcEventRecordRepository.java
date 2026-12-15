package com.shadowbase.repository;

import com.shadowbase.model.CdcEventRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CdcEventRecordRepository extends JpaRepository<CdcEventRecord, Long> {
    List<CdcEventRecord> findTop200ByOrderByCapturedAtDesc();
    List<CdcEventRecord> findAllByOrderByCapturedAtDesc();
}
