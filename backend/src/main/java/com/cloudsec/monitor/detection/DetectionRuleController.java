package com.cloudsec.monitor.detection;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/detection-rules")
public class DetectionRuleController {

    private final DetectionRuleRepository ruleRepository;

    public DetectionRuleController(DetectionRuleRepository ruleRepository) {
        this.ruleRepository = ruleRepository;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST', 'VIEWER')")
    public ResponseEntity<List<DetectionRule>> getDetectionRules() {
        return ResponseEntity.ok(ruleRepository.findAll());
    }
}
