package com.cloudsec.monitor.event;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "security_events")
public class SecurityEvent {

    @Id
    private UUID id;

    @Column(name = "event_type", nullable = false, length = 50)
    private String eventType;

    @Column(nullable = false, length = 50)
    private String source;

    @Column(nullable = false, length = 20)
    private String severity;

    @Column(name = "source_ip", length = 50)
    private String sourceIp;

    @Column(name = "dest_ip", length = 50)
    private String destIp;

    @Column(length = 100)
    private String username;

    @Column(name = "host_name", nullable = false, length = 100)
    private String hostName;

    @Column(name = "correlation_key", nullable = false, length = 200)
    private String correlationKey;

    @Column(name = "blocked_source", nullable = false)
    private boolean blockedSource = false;

    @Column(name = "event_timestamp", nullable = false)
    private Instant eventTimestamp;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_payload", nullable = false, columnDefinition = "jsonb")
    private String rawPayload;

    @Column(name = "created_at", updatable = false)
    private Instant createdAt = Instant.now();

    public SecurityEvent() {
    }

    public SecurityEvent(UUID id, String eventType, String source, String severity,
                         String sourceIp, String destIp, String username,
                         String hostName, String correlationKey, boolean blockedSource,
                         Instant eventTimestamp, String rawPayload) {
        this.id = id;
        this.eventType = eventType;
        this.source = source;
        this.severity = severity;
        this.sourceIp = sourceIp;
        this.destIp = destIp;
        this.username = username;
        this.hostName = hostName;
        this.correlationKey = correlationKey;
        this.blockedSource = blockedSource;
        this.eventTimestamp = eventTimestamp;
        this.rawPayload = rawPayload != null ? rawPayload : "{}";
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getSeverity() {
        return severity;
    }

    public void setSeverity(String severity) {
        this.severity = severity;
    }

    public String getSourceIp() {
        return sourceIp;
    }

    public void setSourceIp(String sourceIp) {
        this.sourceIp = sourceIp;
    }

    public String getDestIp() {
        return destIp;
    }

    public void setDestIp(String destIp) {
        this.destIp = destIp;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getHostName() {
        return hostName;
    }

    public void setHostName(String hostName) {
        this.hostName = hostName;
    }

    public String getCorrelationKey() {
        return correlationKey;
    }

    public void setCorrelationKey(String correlationKey) {
        this.correlationKey = correlationKey;
    }

    public boolean isBlockedSource() {
        return blockedSource;
    }

    public void setBlockedSource(boolean blockedSource) {
        this.blockedSource = blockedSource;
    }

    public Instant getEventTimestamp() {
        return eventTimestamp;
    }

    public void setEventTimestamp(Instant eventTimestamp) {
        this.eventTimestamp = eventTimestamp;
    }

    public String getRawPayload() {
        return rawPayload;
    }

    public void setRawPayload(String rawPayload) {
        this.rawPayload = rawPayload;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
