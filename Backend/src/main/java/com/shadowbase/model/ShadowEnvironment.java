package com.shadowbase.model;

import com.shadowbase.model.enums.EngineMode;
import com.shadowbase.model.enums.EnvironmentStatus;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "shadow_environments")
public class ShadowEnvironment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 120)
    private String containerId;

    @Column(length = 120)
    private String dockerImage;

    @Column(nullable = false, length = 500)
    private String jdbcUrl;

    @Column(nullable = false, length = 100)
    private String username;

    @Column(nullable = false, length = 100)
    private String databaseName;

    private Integer mappedPort;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EnvironmentStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private EngineMode engineMode;

    @Column(length = 500)
    private String modeNote;

    @Column(length = 80)
    private String sourceDbKey;

    @Column(length = 120)
    private String branchName;

    @Column(nullable = false)
    private boolean activeTarget;

    @Column(nullable = false)
    private int tableCount;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    private Instant lastCheckedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        this.lastCheckedAt = now;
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

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getContainerId() {
        return containerId;
    }

    public void setContainerId(String containerId) {
        this.containerId = containerId;
    }

    public String getDockerImage() {
        return dockerImage;
    }

    public void setDockerImage(String dockerImage) {
        this.dockerImage = dockerImage;
    }

    public String getJdbcUrl() {
        return jdbcUrl;
    }

    public void setJdbcUrl(String jdbcUrl) {
        this.jdbcUrl = jdbcUrl;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getDatabaseName() {
        return databaseName;
    }

    public void setDatabaseName(String databaseName) {
        this.databaseName = databaseName;
    }

    public Integer getMappedPort() {
        return mappedPort;
    }

    public void setMappedPort(Integer mappedPort) {
        this.mappedPort = mappedPort;
    }

    public EnvironmentStatus getStatus() {
        return status;
    }

    public void setStatus(EnvironmentStatus status) {
        this.status = status;
    }

    public EngineMode getEngineMode() {
        return engineMode;
    }

    public void setEngineMode(EngineMode engineMode) {
        this.engineMode = engineMode;
    }

    public String getModeNote() {
        return modeNote;
    }

    public void setModeNote(String modeNote) {
        this.modeNote = modeNote;
    }

    public boolean isActiveTarget() {
        return activeTarget;
    }

    public void setActiveTarget(boolean activeTarget) {
        this.activeTarget = activeTarget;
    }

    public int getTableCount() {
        return tableCount;
    }

    public void setTableCount(int tableCount) {
        this.tableCount = tableCount;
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

    public Instant getLastCheckedAt() {
        return lastCheckedAt;
    }

    public void setLastCheckedAt(Instant lastCheckedAt) {
        this.lastCheckedAt = lastCheckedAt;
    }

    public String getSourceDbKey() {
        return sourceDbKey;
    }

    public void setSourceDbKey(String sourceDbKey) {
        this.sourceDbKey = sourceDbKey;
    }

    public String getBranchName() {
        return branchName;
    }

    public void setBranchName(String branchName) {
        this.branchName = branchName;
    }
}
