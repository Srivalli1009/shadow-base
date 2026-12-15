package com.shadowbase.model;

import com.shadowbase.model.enums.MigrationStatus;
import com.shadowbase.model.enums.RiskLevel;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Entity
@Table(name = "migration_executions")
public class MigrationExecution {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long scriptId;

    @Column(nullable = false, length = 160)
    private String scriptName;

    @Column(nullable = false)
    private Long environmentId;

    @Column(nullable = false, length = 120)
    private String environmentName;

    @Lob
    @Column(nullable = false, columnDefinition = "TEXT")
    private String sqlContent;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private MigrationStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private RiskLevel riskLevel;

    private int warningCount;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String warningsSummary;

    private int statementsExecuted;

    private int rowsAffected;

    private long executionTimeMs;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String errorMessage;

    @Column(nullable = false, updatable = false)
    private Instant executedAt;

    @Transient
    private List<String> resultColumns;

    @Transient
    private List<Map<String, Object>> resultRows;

    @PrePersist
    protected void onCreate() {
        if (this.executedAt == null) {
            this.executedAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getScriptId() {
        return scriptId;
    }

    public void setScriptId(Long scriptId) {
        this.scriptId = scriptId;
    }

    public String getScriptName() {
        return scriptName;
    }

    public void setScriptName(String scriptName) {
        this.scriptName = scriptName;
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

    public String getSqlContent() {
        return sqlContent;
    }

    public void setSqlContent(String sqlContent) {
        this.sqlContent = sqlContent;
    }

    public MigrationStatus getStatus() {
        return status;
    }

    public void setStatus(MigrationStatus status) {
        this.status = status;
    }

    public RiskLevel getRiskLevel() {
        return riskLevel;
    }

    public void setRiskLevel(RiskLevel riskLevel) {
        this.riskLevel = riskLevel;
    }

    public int getWarningCount() {
        return warningCount;
    }

    public void setWarningCount(int warningCount) {
        this.warningCount = warningCount;
    }

    public String getWarningsSummary() {
        return warningsSummary;
    }

    public void setWarningsSummary(String warningsSummary) {
        this.warningsSummary = warningsSummary;
    }

    public int getStatementsExecuted() {
        return statementsExecuted;
    }

    public void setStatementsExecuted(int statementsExecuted) {
        this.statementsExecuted = statementsExecuted;
    }

    public int getRowsAffected() {
        return rowsAffected;
    }

    public void setRowsAffected(int rowsAffected) {
        this.rowsAffected = rowsAffected;
    }

    public long getExecutionTimeMs() {
        return executionTimeMs;
    }

    public void setExecutionTimeMs(long executionTimeMs) {
        this.executionTimeMs = executionTimeMs;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public Instant getExecutedAt() {
        return executedAt;
    }

    public void setExecutedAt(Instant executedAt) {
        this.executedAt = executedAt;
    }

    public List<String> getResultColumns() {
        return resultColumns;
    }

    public void setResultColumns(List<String> resultColumns) {
        this.resultColumns = resultColumns;
    }

    public List<Map<String, Object>> getResultRows() {
        return resultRows;
    }

    public void setResultRows(List<Map<String, Object>> resultRows) {
        this.resultRows = resultRows;
    }
}
