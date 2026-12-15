package com.shadowbase.model;

import com.shadowbase.model.enums.RiskLevel;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "migration_scripts")
public class MigrationScript {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 160)
    private String name;

    @Column(length = 400)
    private String description;

    @Lob
    @Column(nullable = false, columnDefinition = "TEXT")
    private String sqlContent;

    @Column(length = 200)
    private String tags;

    @Enumerated(EnumType.STRING)
    @Column(length = 24)
    private RiskLevel lastRiskLevel;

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

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getSqlContent() {
        return sqlContent;
    }

    public void setSqlContent(String sqlContent) {
        this.sqlContent = sqlContent;
    }

    public String getTags() {
        return tags;
    }

    public void setTags(String tags) {
        this.tags = tags;
    }

    public RiskLevel getLastRiskLevel() {
        return lastRiskLevel;
    }

    public void setLastRiskLevel(RiskLevel lastRiskLevel) {
        this.lastRiskLevel = lastRiskLevel;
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
