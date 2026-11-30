package com.cloudsec.monitor.detection;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "sequence_tracking_instances", uniqueConstraints = {
        @UniqueConstraint(name = "uq_active_sequence_instance", columnNames = {"rule_id", "correlation_key"})
})
public class SequenceTrackingInstance {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rule_id", nullable = false)
    private DetectionRule rule;

    @Column(name = "correlation_key", nullable = false, length = 200)
    private String correlationKey;

    @Column(name = "current_stage", nullable = false)
    private int currentStage = 1;

    @Column(name = "current_stage_count", nullable = false)
    private int currentStageCount = 1;

    @Column(name = "stage_started_at", nullable = false)
    private Instant stageStartedAt = Instant.now();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "matched_event_ids", nullable = false, columnDefinition = "jsonb")
    private String matchedEventIds = "[]";

    @Column(name = "last_source_ip", length = 50)
    private String lastSourceIp;

    @Column(name = "last_event_timestamp", nullable = false)
    private Instant lastEventTimestamp = Instant.now();

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", updatable = false)
    private Instant createdAt = Instant.now();

    public SequenceTrackingInstance() {
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public DetectionRule getRule() {
        return rule;
    }

    public void setRule(DetectionRule rule) {
        this.rule = rule;
    }

    public String getCorrelationKey() {
        return correlationKey;
    }

    public void setCorrelationKey(String correlationKey) {
        this.correlationKey = correlationKey;
    }

    public int getCurrentStage() {
        return currentStage;
    }

    public void setCurrentStage(int currentStage) {
        this.currentStage = currentStage;
    }

    public int getCurrentStageCount() {
        return currentStageCount;
    }

    public void setCurrentStageCount(int currentStageCount) {
        this.currentStageCount = currentStageCount;
    }

    public Instant getStageStartedAt() {
        return stageStartedAt;
    }

    public void setStageStartedAt(Instant stageStartedAt) {
        this.stageStartedAt = stageStartedAt;
    }

    public String getMatchedEventIds() {
        return matchedEventIds;
    }

    public void setMatchedEventIds(String matchedEventIds) {
        this.matchedEventIds = matchedEventIds;
    }

    public String getLastSourceIp() {
        return lastSourceIp;
    }

    public void setLastSourceIp(String lastSourceIp) {
        this.lastSourceIp = lastSourceIp;
    }

    public Instant getLastEventTimestamp() {
        return lastEventTimestamp;
    }

    public void setLastEventTimestamp(Instant lastEventTimestamp) {
        this.lastEventTimestamp = lastEventTimestamp;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
