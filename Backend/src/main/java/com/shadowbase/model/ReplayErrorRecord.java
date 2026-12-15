package com.shadowbase.model;

import com.shadowbase.model.enums.ErrorCategory;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "replay_error_records")
public class ReplayErrorRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 40)
    private String sourceType;

    private Long environmentId;

    @Column(length = 120)
    private String environmentName;

    @Column(length = 100)
    private String tableName;

    @Column(length = 30)
    private String operation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private ErrorCategory category;

    @Column(length = 20)
    private String sqlState;

    @Lob
    @Column(nullable = false, columnDefinition = "TEXT")
    private String errorMessage;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String failedSql;

    @Column(length = 500)
    private String remediationHint;

    @Column(nullable = false, updatable = false)
    private Instant occurredAt;

    @PrePersist
    protected void onCreate() {
        if (this.occurredAt == null) {
            this.occurredAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getSourceType() {
        return sourceType;
    }

    public void setSourceType(String sourceType) {
        this.sourceType = sourceType;
    }

    public Long getEnvironmentId() {
        return environmentId;
    }

    public void setEnvironmentId(Long environmentId) {
        this.environmentId = environmentId;
    }

    public String getEnvironmentName() {
        return environmentName;
    }

    public void setEnvironmentName(String environmentName) {
        this.environmentName = environmentName;
    }

    public String getTableName() {
        return tableName;
    }

    public void setTableName(String tableName) {
        this.tableName = tableName;
    }

    public String getOperation() {
        return operation;
    }

    public void setOperation(String operation) {
        this.operation = operation;
    }

    public ErrorCategory getCategory() {
        return category;
    }

    public void setCategory(ErrorCategory category) {
        this.category = category;
    }

    public String getSqlState() {
        return sqlState;
    }

    public void setSqlState(String sqlState) {
        this.sqlState = sqlState;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public String getFailedSql() {
        return failedSql;
    }

    public void setFailedSql(String failedSql) {
        this.failedSql = failedSql;
    }

    public String getRemediationHint() {
        return remediationHint;
    }

    public void setRemediationHint(String remediationHint) {
        this.remediationHint = remediationHint;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(Instant occurredAt) {
        this.occurredAt = occurredAt;
    }
}
