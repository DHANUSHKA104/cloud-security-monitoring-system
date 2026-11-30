package com.cloudsec.monitor.detection;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "detection_rules")
public class DetectionRule {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @Column(nullable = false, unique = true, length = 50)
    private String code;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "rule_type", nullable = false, length = 30)
    private String ruleType; // THRESHOLD, SEQUENCE

    @Column(name = "match_event_type", length = 50)
    private String matchEventType;

    @Column(name = "group_by_field", length = 50)
    private String groupByField; // source_ip, username

    @Column(name = "mitre_technique", nullable = false, length = 50)
    private String mitreTechnique;

    @Column(nullable = false, length = 20)
    private String severity;

    @Column(name = "time_window_seconds", nullable = false)
    private int timeWindowSeconds;

    @Column(name = "threshold_count")
    private Integer thresholdCount;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "sequence_definition", columnDefinition = "jsonb")
    private String sequenceDefinition;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(name = "created_at", updatable = false)
    private Instant createdAt = Instant.now();

    public DetectionRule() {
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getRuleType() {
        return ruleType;
    }

    public void setRuleType(String ruleType) {
        this.ruleType = ruleType;
    }

    public String getMatchEventType() {
        return matchEventType;
    }

    public void setMatchEventType(String matchEventType) {
        this.matchEventType = matchEventType;
    }

    public String getGroupByField() {
        return groupByField;
    }

    public void setGroupByField(String groupByField) {
        this.groupByField = groupByField;
    }

    public String getMitreTechnique() {
        return mitreTechnique;
    }

    public void setMitreTechnique(String mitreTechnique) {
        this.mitreTechnique = mitreTechnique;
    }

    public String getSeverity() {
        return severity;
    }

    public void setSeverity(String severity) {
        this.severity = severity;
    }

    public int getTimeWindowSeconds() {
        return timeWindowSeconds;
    }

    public void setTimeWindowSeconds(int timeWindowSeconds) {
        this.timeWindowSeconds = timeWindowSeconds;
    }

    public Integer getThresholdCount() {
        return thresholdCount;
    }

    public void setThresholdCount(Integer thresholdCount) {
        this.thresholdCount = thresholdCount;
    }

    public String getSequenceDefinition() {
        return sequenceDefinition;
    }

    public void setSequenceDefinition(String sequenceDefinition) {
        this.sequenceDefinition = sequenceDefinition;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
