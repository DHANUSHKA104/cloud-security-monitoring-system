package com.cloudsec.monitor.detection.dto;

import com.cloudsec.monitor.detection.Alert;
import com.cloudsec.monitor.detection.AlertEvidence;
import com.cloudsec.monitor.event.dto.SecurityEventDto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

public class AlertResponse {

    private UUID id;
    private String ruleCode;
    private String ruleName;
    private String mitreTechnique;
    private UUID incidentId;
    private String title;
    private String severity;
    private String status;
    private String source;
    private String sourceIp;
    private String username;
    private String hostName;
    private String correlationKey;
    private int eventCount;
    private String dedupKey;
    private Instant firstSeenAt;
    private Instant lastSeenAt;
    private Instant createdAt;
    private List<EvidenceItem> evidence;

    public static class EvidenceItem {
        private Long id;
        private int stepOrder;
        private String rationale;
        private SecurityEventDto event;

        public static EvidenceItem from(AlertEvidence ev) {
            EvidenceItem item = new EvidenceItem();
            item.setId(ev.getId());
            item.setStepOrder(ev.getStepOrder());
            item.setRationale(ev.getRationale());
            if (ev.getEvent() != null) {
                item.setEvent(SecurityEventDto.fromEntity(ev.getEvent()));
            }
            return item;
        }

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public int getStepOrder() {
            return stepOrder;
        }

        public void setStepOrder(int stepOrder) {
            this.stepOrder = stepOrder;
        }

        public String getRationale() {
            return rationale;
        }

        public void setRationale(String rationale) {
            this.rationale = rationale;
        }

        public SecurityEventDto getEvent() {
            return event;
        }

        public void setEvent(SecurityEventDto event) {
            this.event = event;
        }
    }

    public static AlertResponse fromEntity(Alert alert, List<AlertEvidence> evidenceList) {
        AlertResponse res = new AlertResponse();
        res.setId(alert.getId());
        if (alert.getRule() != null) {
            res.setRuleCode(alert.getRule().getCode());
            res.setRuleName(alert.getRule().getName());
            res.setMitreTechnique(alert.getRule().getMitreTechnique());
        }
        res.setIncidentId(alert.getIncidentId());
        res.setTitle(alert.getTitle());
        res.setSeverity(alert.getSeverity());
        res.setStatus(alert.getStatus());
        res.setSource(alert.getSource() != null ? alert.getSource() : "AGENT");
        res.setSourceIp(alert.getSourceIp());
        res.setUsername(alert.getUsername());
        res.setHostName(alert.getHostName());
        res.setCorrelationKey(alert.getCorrelationKey());
        res.setEventCount(alert.getEventCount());
        res.setDedupKey(alert.getDedupKey());
        res.setFirstSeenAt(alert.getFirstSeenAt());
        res.setLastSeenAt(alert.getLastSeenAt());
        res.setCreatedAt(alert.getCreatedAt());

        if (evidenceList != null) {
            res.setEvidence(evidenceList.stream().map(EvidenceItem::from).collect(Collectors.toList()));
        }
        return res;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getRuleCode() {
        return ruleCode;
    }

    public void setRuleCode(String ruleCode) {
        this.ruleCode = ruleCode;
    }

    public String getRuleName() {
        return ruleName;
    }

    public void setRuleName(String ruleName) {
        this.ruleName = ruleName;
    }

    public String getMitreTechnique() {
        return mitreTechnique;
    }

    public void setMitreTechnique(String mitreTechnique) {
        this.mitreTechnique = mitreTechnique;
    }

    public UUID getIncidentId() {
        return incidentId;
    }

    public void setIncidentId(UUID incidentId) {
        this.incidentId = incidentId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getSeverity() {
        return severity;
    }

    public void setSeverity(String severity) {
        this.severity = severity;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getSourceIp() {
        return sourceIp;
    }

    public void setSourceIp(String sourceIp) {
        this.sourceIp = sourceIp;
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

    public int getEventCount() {
        return eventCount;
    }

    public void setEventCount(int eventCount) {
        this.eventCount = eventCount;
    }

    public String getDedupKey() {
        return dedupKey;
    }

    public void setDedupKey(String dedupKey) {
        this.dedupKey = dedupKey;
    }

    public Instant getFirstSeenAt() {
        return firstSeenAt;
    }

    public void setFirstSeenAt(Instant firstSeenAt) {
        this.firstSeenAt = firstSeenAt;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public void setLastSeenAt(Instant lastSeenAt) {
        this.lastSeenAt = lastSeenAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public List<EvidenceItem> getEvidence() {
        return evidence;
    }

    public void setEvidence(List<EvidenceItem> evidence) {
        this.evidence = evidence;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }
}
