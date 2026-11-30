package com.cloudsec.monitor.detection;

import com.cloudsec.monitor.common.dto.PageResponse;
import com.cloudsec.monitor.common.exception.ApiException;
import com.cloudsec.monitor.common.exception.ErrorCode;
import com.cloudsec.monitor.detection.dto.AlertResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/alerts")
public class AlertController {

    private final AlertRepository alertRepository;
    private final AlertEvidenceRepository evidenceRepository;

    public AlertController(AlertRepository alertRepository, AlertEvidenceRepository evidenceRepository) {
        this.alertRepository = alertRepository;
        this.evidenceRepository = evidenceRepository;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST', 'VIEWER')")
    public ResponseEntity<PageResponse<AlertResponse>> getAlerts(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String severity,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        int pageSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(Math.max(page, 0), pageSize);

        Page<Alert> alertPage = alertRepository.findAllByOrderByLastSeenAtDesc(pageable);

        List<AlertResponse> dtoList = alertPage.getContent().stream()
                .filter(a -> status == null || status.isBlank() || a.getStatus().equalsIgnoreCase(status))
                .filter(a -> severity == null || severity.isBlank() || a.getSeverity().equalsIgnoreCase(severity))
                .map(a -> AlertResponse.fromEntity(a, null))
                .collect(Collectors.toList());

        return ResponseEntity.ok(PageResponse.of(alertPage, dtoList));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST', 'VIEWER')")
    public ResponseEntity<AlertResponse> getAlertById(@PathVariable("id") UUID id) {
        Alert alert = alertRepository.findById(id)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Alert not found with ID: " + id));

        List<AlertEvidence> evidenceList = evidenceRepository.findByAlertIdOrderByStepOrderAsc(id);
        return ResponseEntity.ok(AlertResponse.fromEntity(alert, evidenceList));
    }

    @PostMapping("/{id}/resolve")
    @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST')")
    public ResponseEntity<AlertResponse> resolveAlert(@PathVariable("id") UUID id) {
        Alert alert = alertRepository.findById(id)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Alert not found with ID: " + id));

        alert.setStatus("RESOLVED");
        Alert saved = alertRepository.save(alert);
        return ResponseEntity.ok(AlertResponse.fromEntity(saved, null));
    }

    @GetMapping("/stats")
    @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST', 'VIEWER')")
    public ResponseEntity<Map<String, Object>> getAlertStats() {
        long activeCount = alertRepository.countByStatusNotIn(List.of("RESOLVED", "CLOSED"));
        long criticalCount = alertRepository.countBySeverityAndStatusNotIn("CRITICAL", List.of("RESOLVED", "CLOSED"));
        long highCount = alertRepository.countBySeverityAndStatusNotIn("HIGH", List.of("RESOLVED", "CLOSED"));
        long mediumCount = alertRepository.countBySeverityAndStatusNotIn("MEDIUM", List.of("RESOLVED", "CLOSED"));
        long lowCount = alertRepository.countBySeverityAndStatusNotIn("LOW", List.of("RESOLVED", "CLOSED"));

        return ResponseEntity.ok(Map.of(
                "activeAlerts", activeCount,
                "critical", criticalCount,
                "high", highCount,
                "medium", mediumCount,
                "low", lowCount
        ));
    }
}
