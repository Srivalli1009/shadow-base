package com.shadowbase.dto;

public record GenerateTrafficRequest(
        Integer count,
        String tableName,
        String operation,
        String sourceDbKey,
        Long targetEnvironmentId
) {
    public GenerateTrafficRequest(Integer count, String tableName, String operation) {
        this(count, tableName, operation, null, null);
    }
}
