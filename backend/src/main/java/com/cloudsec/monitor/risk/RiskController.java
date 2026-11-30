package com.cloudsec.monitor.risk;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/risk")
public class RiskController {

    private final RiskScoringService riskService;

    public RiskController(RiskScoringService riskService) {
        this.riskService = riskService;
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST', 'VIEWER')")
    public ResponseEntity<Map<String, Object>> getOrganizationSummary() {
        return ResponseEntity.ok(riskService.calculateOrganizationSummary());
    }

    @GetMapping("/assets/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST', 'VIEWER')")
    public ResponseEntity<Map<String, Object>> getAssetRisk(@PathVariable("id") UUID assetId) {
        return ResponseEntity.ok(riskService.calculateAssetRisk(assetId));
    }

    @GetMapping("/users/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST')")
    public ResponseEntity<Map<String, Object>> getUserRisk(@PathVariable("id") UUID userId) {
        return ResponseEntity.ok(riskService.calculateUserRisk(userId));
    }

    @GetMapping("/weights")
    @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST', 'VIEWER')")
    public ResponseEntity<List<RiskConfig>> getWeights() {
        return ResponseEntity.ok(riskService.getAllWeights());
    }

    @PutMapping("/weights")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, String>> updateWeights(@RequestBody Map<String, Double> weights) {
        riskService.updateWeightsBatch(weights);
        return ResponseEntity.ok(Map.of("message", "Risk weights updated successfully"));
    }

    @GetMapping("/history")
    @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST', 'VIEWER')")
    public ResponseEntity<List<RiskScoreHistory>> getHistory(
            @RequestParam String entityType,
            @RequestParam String entityId
    ) {
        return ResponseEntity.ok(riskService.getHistory(entityType.toUpperCase(), entityId));
    }
}
