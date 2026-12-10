package com.cloudsec.monitor.asset;

import com.cloudsec.monitor.asset.dto.AssetResponse;
import com.cloudsec.monitor.asset.dto.AssetStatsResponse;
import com.cloudsec.monitor.asset.dto.CreateAssetRequest;
import com.cloudsec.monitor.asset.dto.UpdateAssetRequest;
import com.cloudsec.monitor.vulnerability.AssetPackage;
import com.cloudsec.monitor.vulnerability.AssetPackageRepository;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/assets")
public class AssetController {

    private final AssetService assetService;
    private final AssetPackageRepository assetPackageRepository;

    @Autowired
    public AssetController(AssetService assetService, AssetPackageRepository assetPackageRepository) {
        this.assetService = assetService;
        this.assetPackageRepository = assetPackageRepository;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('VIEWER', 'ANALYST', 'ADMIN')")
    public ResponseEntity<Page<AssetResponse>> getAssets(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) AssetType type,
            @RequestParam(required = false) CloudProvider cloudProvider,
            @RequestParam(required = false) Criticality criticality,
            @RequestParam(required = false) AssetStatus status,
            @RequestParam(required = false) Boolean active,
            @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(assetService.getAssets(search, type, cloudProvider, criticality, status, active, pageable));
    }

    @GetMapping("/stats")
    @PreAuthorize("hasAnyRole('VIEWER', 'ANALYST', 'ADMIN')")
    public ResponseEntity<AssetStatsResponse> getAssetStats() {
        return ResponseEntity.ok(assetService.getAssetStats());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('VIEWER', 'ANALYST', 'ADMIN')")
    public ResponseEntity<AssetResponse> getAssetById(@PathVariable UUID id) {
        return ResponseEntity.ok(assetService.getAssetById(id));
    }

    @GetMapping("/{id}/packages")
    @PreAuthorize("hasAnyRole('VIEWER', 'ANALYST', 'ADMIN')")
    public ResponseEntity<List<Map<String, Object>>> getAssetPackages(@PathVariable UUID id) {
        // Ensure asset exists before returning package inventory
        assetService.getAssetById(id);
        List<Map<String, Object>> packages = assetPackageRepository.findByAssetId(id).stream()
                .sorted(Comparator.comparing(AssetPackage::getPackageName, String.CASE_INSENSITIVE_ORDER))
                .map(pkg -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", pkg.getId());
                    item.put("packageName", pkg.getPackageName());
                    item.put("cveProduct", pkg.getCveProduct());
                    item.put("installedVersion", pkg.getInstalledVersion());
                    item.put("architecture", pkg.getArchitecture());
                    item.put("lastScannedAt", pkg.getLastScannedAt());
                    return item;
                })
                .toList();
        return ResponseEntity.ok(packages);
    }

    @GetMapping("/code/{code}")
    @PreAuthorize("hasAnyRole('VIEWER', 'ANALYST', 'ADMIN')")
    public ResponseEntity<AssetResponse> getAssetByCode(@PathVariable String code) {
        return ResponseEntity.ok(assetService.getAssetByCode(code));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AssetResponse> createAsset(@Valid @RequestBody CreateAssetRequest request) {
        AssetResponse created = assetService.createAsset(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AssetResponse> updateAsset(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateAssetRequest request
    ) {
        return ResponseEntity.ok(assetService.updateAsset(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteAsset(@PathVariable UUID id) {
        assetService.deleteAsset(id);
        return ResponseEntity.noContent().build();
    }
}
