package com.cloudsec.monitor.compliance;

import com.cloudsec.monitor.common.dto.PageResponse;
import com.cloudsec.monitor.compliance.dto.ComplianceGapResponse;
import com.cloudsec.monitor.compliance.dto.CreateComplianceGapRequest;
import com.cloudsec.monitor.compliance.dto.UpdateComplianceGapRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/compliance-gaps")
public class ComplianceGapController {

    private final ComplianceGapService complianceGapService;

    public ComplianceGapController(ComplianceGapService complianceGapService) {
        this.complianceGapService = complianceGapService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('VIEWER','ANALYST','ADMIN')")
    public ResponseEntity<PageResponse<ComplianceGapResponse>> list(
            @RequestParam(required = false) UUID assetId,
            @RequestParam(required = false) String framework,
            @RequestParam(required = false) ComplianceSeverity severity,
            @RequestParam(required = false) ComplianceStatus status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "detectedAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir
    ) {
        Sort sort = sortDir.equalsIgnoreCase("asc")
                ? Sort.by(sortBy).ascending()
                : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);
        return ResponseEntity.ok(
                complianceGapService.getComplianceGaps(assetId, framework, severity, status, search, pageable)
        );
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('VIEWER','ANALYST','ADMIN')")
    public ResponseEntity<ComplianceGapResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(complianceGapService.getById(id));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ANALYST','ADMIN')")
    public ResponseEntity<ComplianceGapResponse> create(
            @Valid @RequestBody CreateComplianceGapRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(complianceGapService.create(request));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAnyRole('ANALYST','ADMIN')")
    public ResponseEntity<ComplianceGapResponse> update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateComplianceGapRequest request
    ) {
        return ResponseEntity.ok(complianceGapService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        complianceGapService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
