package com.shadowbase.model;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "database_branches")
public class DatabaseBranch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String branchName;

    @Column(nullable = false, length = 80)
    private String sourceDbKey;

    @Column(length = 120)
    private String parentBranchName;

    @Column(nullable = false)
    private Long shadowEnvironmentId;

    @Column(nullable = false, length = 140)
    private String shadowEnvironmentName;

    @Column(nullable = false, length = 30)
    private String status;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getBranchName() {
        return branchName;
    }

    public void setBranchName(String branchName) {
        this.branchName = branchName;
    }

    public String getSourceDbKey() {
        return sourceDbKey;
    }

    public void setSourceDbKey(String sourceDbKey) {
        this.sourceDbKey = sourceDbKey;
    }

    public String getParentBranchName() {
        return parentBranchName;
    }

    public void setParentBranchName(String parentBranchName) {
        this.parentBranchName = parentBranchName;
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

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
