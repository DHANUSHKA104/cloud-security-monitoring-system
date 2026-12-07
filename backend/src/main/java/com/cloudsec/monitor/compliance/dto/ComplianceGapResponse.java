package com.cloudsec.monitor.compliance.dto;

import com.cloudsec.monitor.compliance.ComplianceGap;
import com.cloudsec.monitor.compliance.ComplianceSeverity;
import com.cloudsec.monitor.compliance.ComplianceStatus;

import java.time.Instant;
import java.util.UUID;

public class ComplianceGapResponse {

    private UUID id;
    private UUID assetId;
    private String assetCode;
    private String assetName;
    private String framework;
    private String controlId;
    private String description;
    private ComplianceSeverity severity;
    private ComplianceStatus status;
    private Instant detectedAt;
    private Instant resolvedAt;
    private Instant createdAt;
    private Instant updatedAt;

    public ComplianceGapResponse() {}

    public static ComplianceGapResponse fromEntity(ComplianceGap c) {
        ComplianceGapResponse r = new ComplianceGapResponse();
        r.id          = c.getId();
        r.assetId     = c.getAsset().getId();
        r.assetCode   = c.getAsset().getCode();
        r.assetName   = c.getAsset().getName();
        r.framework   = c.getFramework();
        r.controlId   = c.getControlId();
        r.description = c.getDescription();
        r.severity    = c.getSeverity();
        r.status      = c.getStatus();
        r.detectedAt  = c.getDetectedAt();
        r.resolvedAt  = c.getResolvedAt();
        r.createdAt   = c.getCreatedAt();
        r.updatedAt   = c.getUpdatedAt();
        return r;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getAssetId() { return assetId; }
    public void setAssetId(UUID assetId) { this.assetId = assetId; }

    public String getAssetCode() { return assetCode; }
    public void setAssetCode(String assetCode) { this.assetCode = assetCode; }

    public String getAssetName() { return assetName; }
    public void setAssetName(String assetName) { this.assetName = assetName; }

    public String getFramework() { return framework; }
    public void setFramework(String framework) { this.framework = framework; }

    public String getControlId() { return controlId; }
    public void setControlId(String controlId) { this.controlId = controlId; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public ComplianceSeverity getSeverity() { return severity; }
    public void setSeverity(ComplianceSeverity severity) { this.severity = severity; }

    public ComplianceStatus getStatus() { return status; }
    public void setStatus(ComplianceStatus status) { this.status = status; }

    public Instant getDetectedAt() { return detectedAt; }
    public void setDetectedAt(Instant detectedAt) { this.detectedAt = detectedAt; }

    public Instant getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(Instant resolvedAt) { this.resolvedAt = resolvedAt; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
