package com.shadowbase.model;

import com.shadowbase.model.enums.CdcOperation;
import com.shadowbase.model.enums.ReplayStatus;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "cdc_event_records")
public class CdcEventRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String eventUuid;

    @Column(nullable = false, length = 160)
    private String topic;

    @Column(nullable = false, length = 100)
    private String tableName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CdcOperation operation;

    @Column(nullable = false, length = 30)
    private String sourceMode;

    @Lob
    @Column(nullable = false, columnDefinition = "TEXT")
    private String rawPayloadJson;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String generatedSql;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReplayStatus replayStatus;

    private Long targetEnvironmentId;

    @Column(length = 120)
    private String targetEnvironmentName;

    private long executionTimeMs;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String errorMessage;

    @Column(nullable = false, updatable = false)
    private Instant capturedAt;

    private Instant replayedAt;

    @PrePersist
    protected void onCreate() {
        if (this.capturedAt == null) {
            this.capturedAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getEventUuid() {
        return eventUuid;
    }

    public void setEventUuid(String eventUuid) {
        this.eventUuid = eventUuid;
    }

    public String getTopic() {
        return topic;
    }

    public void setTopic(String topic) {
        this.topic = topic;
    }

    public String getTableName() {
        return tableName;
    }

    public void setTableName(String tableName) {
        this.tableName = tableName;
    }

    public CdcOperation getOperation() {
        return operation;
    }

    public void setOperation(CdcOperation operation) {
        this.operation = operation;
    }

    public String getSourceMode() {
        return sourceMode;
    }

    public void setSourceMode(String sourceMode) {
        this.sourceMode = sourceMode;
    }

    public String getRawPayloadJson() {
        return rawPayloadJson;
    }

    public void setRawPayloadJson(String rawPayloadJson) {
        this.rawPayloadJson = rawPayloadJson;
    }

    public String getGeneratedSql() {
        return generatedSql;
    }

    public void setGeneratedSql(String generatedSql) {
        this.generatedSql = generatedSql;
    }

    public ReplayStatus getReplayStatus() {
        return replayStatus;
    }

    public void setReplayStatus(ReplayStatus replayStatus) {
        this.replayStatus = replayStatus;
    }

    public Long getTargetEnvironmentId() {
        return targetEnvironmentId;
    }

    public void setTargetEnvironmentId(Long targetEnvironmentId) {
        this.targetEnvironmentId = targetEnvironmentId;
    }

    public String getTargetEnvironmentName() {
        return targetEnvironmentName;
    }

    public void setTargetEnvironmentName(String targetEnvironmentName) {
        this.targetEnvironmentName = targetEnvironmentName;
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

    public Instant getCapturedAt() {
        return capturedAt;
    }

    public void setCapturedAt(Instant capturedAt) {
        this.capturedAt = capturedAt;
    }

    public Instant getReplayedAt() {
        return replayedAt;
    }

    public void setReplayedAt(Instant replayedAt) {
        this.replayedAt = replayedAt;
    }
}
