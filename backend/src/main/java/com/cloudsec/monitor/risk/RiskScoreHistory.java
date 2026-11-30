package com.cloudsec.monitor.risk;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "risk_score_history", indexes = {
        @Index(name = "idx_risk_hist", columnList = "entity_type, entity_id, recorded_at")
})
public class RiskScoreHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "entity_type", nullable = false, length = 20)
    private String entityType; // ASSET, USER

    @Column(name = "entity_id", nullable = false, length = 100)
    private String entityId;

    @Column(nullable = false)
    private int score;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt = Instant.now();

    public RiskScoreHistory() {
    }

    public RiskScoreHistory(String entityType, String entityId, int score) {
        this.entityType = entityType;
        this.entityId = entityId;
        this.score = score;
        this.recordedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getEntityType() {
        return entityType;
    }

    public void setEntityType(String entityType) {
        this.entityType = entityType;
    }

    public String getEntityId() {
        return entityId;
    }

    public void setEntityId(String entityId) {
        this.entityId = entityId;
    }

    public int getScore() {
        return score;
    }

    public void setScore(int score) {
        this.score = score;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }

    public void setRecordedAt(Instant recordedAt) {
        this.recordedAt = recordedAt;
    }
}
