package com.shadowbase.dto;

import com.shadowbase.model.enums.EngineMode;
import com.shadowbase.model.enums.EnvironmentStatus;

import java.time.Instant;
import java.util.List;

public record EnvironmentResponse(
        Long id,
        String name,
        String containerId,
        String dockerImage,
        String jdbcUrl,
        String username,
        String databaseName,
        Integer mappedPort,
        EnvironmentStatus status,
        EngineMode engineMode,
        String modeNote,
        String sourceDbKey,
        String branchName,
        boolean activeTarget,
        boolean connected,
        long latencyMs,
        int tableCount,
        List<TableMetadata> tables,
        Instant createdAt,
        Instant updatedAt,
        Instant lastCheckedAt
) {
    public record TableMetadata(
            String tableName,
            long rowCount,
            List<ColumnMetadata> columns
    ) {
    }

    public record ColumnMetadata(
            String name,
            String type,
            boolean nullable
    ) {
    }
}
