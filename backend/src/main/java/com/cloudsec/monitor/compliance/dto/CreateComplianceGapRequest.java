package com.cloudsec.monitor.compliance.dto;

import com.cloudsec.monitor.compliance.ComplianceSeverity;
import com.cloudsec.monitor.compliance.ComplianceStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public class CreateComplianceGapRequest {

    @NotNull(message = "assetId is required")
    private UUID assetId;

    @NotBlank(message = "framework is required")
    @Size(max = 50, message = "framework must not exceed 50 characters")
    private String framework;

    @NotBlank(message = "controlId is required")
    @Size(max = 50, message = "controlId must not exceed 50 characters")
    private String controlId;

    @NotBlank(message = "description is required")
    private String description;

    @NotNull(message = "severity is required")
    private ComplianceSeverity severity;

    private ComplianceStatus status;

    private Instant detectedAt;

    public UUID getAssetId() { return assetId; }
    public void setAssetId(UUID assetId) { this.assetId = assetId; }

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
}
