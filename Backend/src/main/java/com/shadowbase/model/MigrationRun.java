package com.shadowbase.model;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "migration_runs")
public class MigrationRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 80)
    private String sourceDbKey;

    @Column(nullable = false, length = 140)
    private String sourceDbName;

    private Long shadowEnvironmentId;

    @Column(length = 140)
    private String shadowEnvironmentName;

    @Column(nullable = false)
    private int currentStep;

    @Column(nullable = false, length = 40)
    private String status;

    @Column(nullable = false, length = 30)
    private String activeTrafficTarget;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String proposedMigrationSql;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String step1AnalysisJson;

    private int batchSize;

    private int migratedRowsCount;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String step3BatchLogsJson;

    private int cdcSyncedCount;

    private int cdcFailedCount;

    private boolean validationPassed;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String step5ValidationJson;

    private boolean compatibilityPassed;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String step6CompatibilityJson;

    private Instant cutoverAt;

    private Instant rolledBackAt;

    @Column(length = 400)
    private String rollbackReason;

    private Instant cleanedUpAt;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String finalReportJson;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getSourceDbKey() {
        return sourceDbKey;
    }

    public void setSourceDbKey(String sourceDbKey) {
        this.sourceDbKey = sourceDbKey;
    }

    public String getSourceDbName() {
        return sourceDbName;
    }

    public void setSourceDbName(String sourceDbName) {
        this.sourceDbName = sourceDbName;
    }

    public Long getShadowEnvironmentId() {
        return shadowEnvironmentId;
    }

    public void setShadowEnvironmentId(Long shadowEnvironmentId) {
        this.shadowEnvironmentId = shadowEnvironmentId;
    }

    public String getShadowEnvironmentName() {
        return shadowEnvironmentName;
    }

    public void setShadowEnvironmentName(String shadowEnvironmentName) {
        this.shadowEnvironmentName = shadowEnvironmentName;
    }

    public int getCurrentStep() {
        return currentStep;
    }

    public void setCurrentStep(int currentStep) {
        this.currentStep = currentStep;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getActiveTrafficTarget() {
        return activeTrafficTarget;
    }

    public void setActiveTrafficTarget(String activeTrafficTarget) {
        this.activeTrafficTarget = activeTrafficTarget;
    }

    public String getProposedMigrationSql() {
        return proposedMigrationSql;
    }

    public void setProposedMigrationSql(String proposedMigrationSql) {
        this.proposedMigrationSql = proposedMigrationSql;
    }

    public String getStep1AnalysisJson() {
        return step1AnalysisJson;
    }

    public void setStep1AnalysisJson(String step1AnalysisJson) {
        this.step1AnalysisJson = step1AnalysisJson;
    }

    public int getBatchSize() {
        return batchSize;
    }

    public void setBatchSize(int batchSize) {
        this.batchSize = batchSize;
    }

    public int getMigratedRowsCount() {
        return migratedRowsCount;
    }

    public void setMigratedRowsCount(int migratedRowsCount) {
        this.migratedRowsCount = migratedRowsCount;
    }

    public String getStep3BatchLogsJson() {
        return step3BatchLogsJson;
    }

    public void setStep3BatchLogsJson(String step3BatchLogsJson) {
        this.step3BatchLogsJson = step3BatchLogsJson;
    }

    public int getCdcSyncedCount() {
        return cdcSyncedCount;
    }

    public void setCdcSyncedCount(int cdcSyncedCount) {
        this.cdcSyncedCount = cdcSyncedCount;
    }

    public int getCdcFailedCount() {
        return cdcFailedCount;
    }

    public void setCdcFailedCount(int cdcFailedCount) {
        this.cdcFailedCount = cdcFailedCount;
    }

    public boolean isValidationPassed() {
        return validationPassed;
    }

    public void setValidationPassed(boolean validationPassed) {
        this.validationPassed = validationPassed;
    }

    public String getStep5ValidationJson() {
        return step5ValidationJson;
    }

    public void setStep5ValidationJson(String step5ValidationJson) {
        this.step5ValidationJson = step5ValidationJson;
    }

    public boolean isCompatibilityPassed() {
        return compatibilityPassed;
    }

    public void setCompatibilityPassed(boolean compatibilityPassed) {
        this.compatibilityPassed = compatibilityPassed;
    }

    public String getStep6CompatibilityJson() {
        return step6CompatibilityJson;
    }

    public void setStep6CompatibilityJson(String step6CompatibilityJson) {
        this.step6CompatibilityJson = step6CompatibilityJson;
    }

    public Instant getCutoverAt() {
        return cutoverAt;
    }

    public void setCutoverAt(Instant cutoverAt) {
        this.cutoverAt = cutoverAt;
    }

    public Instant getRolledBackAt() {
        return rolledBackAt;
    }

    public void setRolledBackAt(Instant rolledBackAt) {
        this.rolledBackAt = rolledBackAt;
    }

    public String getRollbackReason() {
        return rollbackReason;
    }

    public void setRollbackReason(String rollbackReason) {
        this.rollbackReason = rollbackReason;
    }

    public Instant getCleanedUpAt() {
        return cleanedUpAt;
    }

    public void setCleanedUpAt(Instant cleanedUpAt) {
        this.cleanedUpAt = cleanedUpAt;
    }

    public String getFinalReportJson() {
        return finalReportJson;
    }

    public void setFinalReportJson(String finalReportJson) {
        this.finalReportJson = finalReportJson;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
