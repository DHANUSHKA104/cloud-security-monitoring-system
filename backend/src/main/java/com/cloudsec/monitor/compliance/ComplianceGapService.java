package com.cloudsec.monitor.compliance;

import com.cloudsec.monitor.asset.Asset;
import com.cloudsec.monitor.asset.AssetRepository;
import com.cloudsec.monitor.common.dto.PageResponse;
import com.cloudsec.monitor.common.exception.ApiException;
import com.cloudsec.monitor.common.exception.ErrorCode;
import com.cloudsec.monitor.compliance.dto.ComplianceGapResponse;
import com.cloudsec.monitor.compliance.dto.CreateComplianceGapRequest;
import com.cloudsec.monitor.compliance.dto.UpdateComplianceGapRequest;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class ComplianceGapService {

    private final ComplianceGapRepository complianceGapRepository;
    private final AssetRepository assetRepository;

    public ComplianceGapService(
            ComplianceGapRepository complianceGapRepository,
            AssetRepository assetRepository
    ) {
        this.complianceGapRepository = complianceGapRepository;
        this.assetRepository = assetRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<ComplianceGapResponse> getComplianceGaps(
            UUID assetId,
            String framework,
            ComplianceSeverity severity,
            ComplianceStatus status,
            String search,
            Pageable pageable
    ) {
        Specification<ComplianceGap> spec = buildSpec(assetId, framework, severity, status, search);
        Page<ComplianceGapResponse> page = complianceGapRepository
                .findAll(spec, pageable)
                .map(ComplianceGapResponse::fromEntity);
        return PageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public ComplianceGapResponse getById(UUID id) {
        return ComplianceGapResponse.fromEntity(findOrThrow(id));
    }

    public ComplianceGapResponse create(CreateComplianceGapRequest req) {
        Asset asset = assetRepository.findById(req.getAssetId())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND,
                        "Asset not found: " + req.getAssetId()));

        ComplianceGap gap = new ComplianceGap();
        gap.setAsset(asset);
        gap.setFramework(req.getFramework());
        gap.setControlId(req.getControlId());
        gap.setDescription(req.getDescription());
        gap.setSeverity(req.getSeverity());
        if (req.getStatus() != null) gap.setStatus(req.getStatus());
        if (req.getDetectedAt() != null) gap.setDetectedAt(req.getDetectedAt());

        return ComplianceGapResponse.fromEntity(complianceGapRepository.save(gap));
    }

    public ComplianceGapResponse update(UUID id, UpdateComplianceGapRequest req) {
        ComplianceGap gap = findOrThrow(id);

        if (req.getFramework() != null) gap.setFramework(req.getFramework());
        if (req.getControlId() != null) gap.setControlId(req.getControlId());
        if (req.getDescription() != null) gap.setDescription(req.getDescription());
        if (req.getSeverity() != null) gap.setSeverity(req.getSeverity());
        if (req.getDetectedAt() != null) gap.setDetectedAt(req.getDetectedAt());

        if (req.getStatus() != null) {
            gap.setStatus(req.getStatus());
            if (req.getStatus() == ComplianceStatus.RESOLVED && gap.getResolvedAt() == null) {
                gap.setResolvedAt(Instant.now());
            } else if (req.getStatus() != ComplianceStatus.RESOLVED) {
                gap.setResolvedAt(null);
            }
        }

        return ComplianceGapResponse.fromEntity(complianceGapRepository.save(gap));
    }

    public void delete(UUID id) {
        if (!complianceGapRepository.existsById(id)) {
            throw new ApiException(ErrorCode.NOT_FOUND, "Compliance gap not found: " + id);
        }
        complianceGapRepository.deleteById(id);
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private ComplianceGap findOrThrow(UUID id) {
        return complianceGapRepository.findById(id)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND,
                        "Compliance gap not found: " + id));
    }

    private Specification<ComplianceGap> buildSpec(
            UUID assetId,
            String framework,
            ComplianceSeverity severity,
            ComplianceStatus status,
            String search
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (assetId != null) {
                predicates.add(cb.equal(root.get("asset").get("id"), assetId));
            }
            if (framework != null && !framework.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("framework")),
                        framework.trim().toLowerCase()));
            }
            if (severity != null) {
                predicates.add(cb.equal(root.get("severity"), severity));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("description")), pattern),
                        cb.like(cb.lower(root.get("controlId")), pattern)
                ));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
