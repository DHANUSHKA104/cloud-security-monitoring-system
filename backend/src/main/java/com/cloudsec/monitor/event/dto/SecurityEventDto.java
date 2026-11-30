package com.cloudsec.monitor.event.dto;

import com.cloudsec.monitor.event.SecurityEvent;

import java.time.Instant;
import java.util.UUID;

public class SecurityEventDto {

    private UUID id;
    private String eventType;
    private String source;
    private String severity;
    private String sourceIp;
    private String destIp;
    private String username;
    private String hostName;
    private String correlationKey;
    private Boolean blockedSource;
    private Instant eventTimestamp;
    private String rawPayload;
    private Instant createdAt;

    public SecurityEventDto() {
    }

    public static SecurityEventDto fromEntity(SecurityEvent e) {
        SecurityEventDto dto = new SecurityEventDto();
        dto.setId(e.getId());
        dto.setEventType(e.getEventType());
        dto.setSource(e.getSource());
        dto.setSeverity(e.getSeverity());
        dto.setSourceIp(e.getSourceIp());
        dto.setDestIp(e.getDestIp());
        dto.setUsername(e.getUsername());
        dto.setHostName(e.getHostName());
        dto.setCorrelationKey(e.getCorrelationKey());
        dto.setBlockedSource(e.isBlockedSource());
        dto.setEventTimestamp(e.getEventTimestamp());
        dto.setRawPayload(e.getRawPayload());
        dto.setCreatedAt(e.getCreatedAt());
        return dto;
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

    public Boolean getBlockedSource() {
        return blockedSource;
    }

    public void setBlockedSource(Boolean blockedSource) {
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
