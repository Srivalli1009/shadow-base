package com.shadowbase.service;

import com.shadowbase.model.ReplayErrorRecord;
import com.shadowbase.model.enums.ErrorCategory;
import com.shadowbase.repository.ReplayErrorRecordRepository;
import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ErrorMonitoringService {

    private final ReplayErrorRecordRepository repository;

    public ErrorMonitoringService(ReplayErrorRecordRepository repository) {
        this.repository = repository;
    }

    public ReplayErrorRecord recordSqlException(String sourceType,
                                                Long environmentId,
                                                String environmentName,
                                                String tableName,
                                                String operation,
                                                SQLException ex,
                                                String failedSql) {
        String message = ex.getMessage() != null ? ex.getMessage() : ex.toString();
        String sqlState = ex.getSQLState() != null ? ex.getSQLState() : "UNKNOWN";
        ErrorCategory category = classify(message, sqlState);
        String hint = buildRemediationHint(category, tableName, message);

        ReplayErrorRecord record = new ReplayErrorRecord();
        record.setSourceType(sourceType);
        record.setEnvironmentId(environmentId);
        record.setEnvironmentName(environmentName);
        record.setTableName(tableName);
        record.setOperation(operation);
        record.setCategory(category);
        record.setSqlState(sqlState);
        record.setErrorMessage(message);
        record.setFailedSql(failedSql);
        record.setRemediationHint(hint);
        return repository.save(record);
    }

    public ReplayErrorRecord recordGeneralError(String sourceType,
                                                Long environmentId,
                                                String environmentName,
                                                String tableName,
                                                String operation,
                                                ErrorCategory category,
                                                String message,
                                                String failedSql,
                                                String hint) {
        ReplayErrorRecord record = new ReplayErrorRecord();
        record.setSourceType(sourceType);
        record.setEnvironmentId(environmentId);
        record.setEnvironmentName(environmentName);
        record.setTableName(tableName);
        record.setOperation(operation);
        record.setCategory(category);
        record.setSqlState("APP");
        record.setErrorMessage(message);
        record.setFailedSql(failedSql);
        record.setRemediationHint(hint);
        return repository.save(record);
    }

    public List<ReplayErrorRecord> getAllErrors() {
        return repository.findAllByOrderByOccurredAtDesc();
    }

    public List<ReplayErrorRecord> getFilteredErrors(ErrorCategory category, String sourceType) {
        return repository.findAllByOrderByOccurredAtDesc().stream()
                .filter(e -> category == null || e.getCategory() == category)
                .filter(e -> sourceType == null || sourceType.isBlank() || sourceType.equalsIgnoreCase(e.getSourceType()))
                .toList();
    }

    public Map<String, Long> getErrorCountsByCategory() {
        return repository.findAllByOrderByOccurredAtDesc().stream()
                .collect(Collectors.groupingBy(
                        e -> e.getCategory().name(),
                        LinkedHashMap::new,
                        Collectors.counting()
                ));
    }

    public void clearErrors() {
        repository.deleteAll();
    }

    private ErrorCategory classify(String message, String sqlState) {
        String lower = message.toLowerCase(Locale.ROOT);
        if (lower.contains("column") && (lower.contains("not found") || lower.contains("does not exist") || lower.contains("unknown column"))
                || "42703".equals(sqlState) || "42S22".equals(sqlState)) {
            return ErrorCategory.MISSING_COLUMN;
        }
        if ((lower.contains("table") || lower.contains("relation")) && (lower.contains("not found") || lower.contains("does not exist"))
                || "42P01".equals(sqlState) || "42S02".equals(sqlState)) {
            return ErrorCategory.MISSING_TABLE;
        }
        if (lower.contains("null not allowed") || lower.contains("violates not-null") || "23502".equals(sqlState)) {
            return ErrorCategory.NOT_NULL_VIOLATION;
        }
        if (lower.contains("referential integrity") || lower.contains("foreign key") || "23503".equals(sqlState)) {
            return ErrorCategory.FOREIGN_KEY_VIOLATION;
        }
        if (lower.contains("unique") || lower.contains("duplicate") || lower.contains("primary key") || "23505".equals(sqlState)) {
            return ErrorCategory.UNIQUE_VIOLATION;
        }
        if (lower.contains("data conversion") || lower.contains("value too long") || lower.contains("invalid input syntax")
                || lower.contains("out of range") || "22001".equals(sqlState) || "22P02".equals(sqlState)) {
            return ErrorCategory.TYPE_MISMATCH;
        }
        if (lower.contains("syntax error") || "42601".equals(sqlState) || "42000".equals(sqlState)) {
            return ErrorCategory.SYNTAX_ERROR;
        }
        if (lower.contains("connection") || lower.contains("closed")) {
            return ErrorCategory.CONNECTION_ERROR;
        }
        return ErrorCategory.UNKNOWN;
    }

    private String buildRemediationHint(ErrorCategory category, String tableName, String message) {
        return switch (category) {
            case MISSING_COLUMN -> "Schema compatibility failure on '" + tableName + "': incoming CDC events still reference a dropped or renamed column. Use an expand-and-contract migration (keep column nullable first, update producers, then drop).";
            case MISSING_TABLE -> "Target table '" + tableName + "' is missing in Shadow DB. Avoid dropping active tables while production traffic still writes to them.";
            case NOT_NULL_VIOLATION -> "A new NOT NULL column lacks a DEFAULT value or incoming CDC row contains NULL. Add a DEFAULT constraint or backfill existing rows before enforcing NOT NULL.";
            case FOREIGN_KEY_VIOLATION -> "Foreign key mismatch detected. Ensure parent rows exist or drop dependent constraints in the right order.";
            case UNIQUE_VIOLATION -> "Duplicate key or unique constraint conflict during replay. Check sequence alignment or idempotent upsert semantics.";
            case TYPE_MISMATCH -> "Column type/length change rejected incoming production data. Widen target column type or convert values cleanly during migration.";
            case SYNTAX_ERROR -> "SQL statement syntax invalid for the target database dialect: " + message;
            case CONNECTION_ERROR -> "Shadow database connection is unavailable. Verify the environment status is RUNNING.";
            case UNKNOWN -> "Review SQL state and statement compatibility against active Shadow DB schema.";
        };
    }
}
