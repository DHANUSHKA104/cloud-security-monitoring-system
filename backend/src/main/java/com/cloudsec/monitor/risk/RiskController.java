
package com.cloudsec.monitor.risk;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/risk")
@PreAuthorize("isAuthenticated()")
public class RiskController {

    private final RiskScoringService riskScoringService;

    public RiskController(RiskScoringService riskScoringService) {
        this.riskScoringService = riskScoringService;
    }

    @GetMapping("/assessment")
    public ResponseEntity<RiskScoringService.RiskAssessment> getRiskAssessment() {
        return ResponseEntity.ok(
                riskScoringService.calculateRiskAssessment()
        );
    }
}
