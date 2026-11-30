package com.cloudsec.monitor.detection;

import com.cloudsec.monitor.event.SecurityEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DetectionEngine {

    private static final Logger log = LoggerFactory.getLogger(DetectionEngine.class);

    private final DetectionRuleRepository ruleRepository;
    private final ThresholdRuleEvaluator thresholdEvaluator;
    private final SequenceRuleEvaluator sequenceEvaluator;
    private final AlertService alertService;

    public DetectionEngine(
            DetectionRuleRepository ruleRepository,
            ThresholdRuleEvaluator thresholdEvaluator,
            SequenceRuleEvaluator sequenceEvaluator,
            AlertService alertService
    ) {
        this.ruleRepository = ruleRepository;
        this.thresholdEvaluator = thresholdEvaluator;
        this.sequenceEvaluator = sequenceEvaluator;
        this.alertService = alertService;
    }

    public void processEvent(SecurityEvent event) {
        List<DetectionRule> rules = ruleRepository.findByEnabledTrue();

        for (DetectionRule rule : rules) {
            try {
                if ("THRESHOLD".equalsIgnoreCase(rule.getRuleType())) {
                    ThresholdRuleEvaluator.MatchResult match = thresholdEvaluator.evaluate(rule, event);
                    if (match.isMatched()) {
                        alertService.createOrUpdateAlert(
                                rule,
                                match.getGroupKey(),
                                event.getSourceIp(),
                                event.getUsername(),
                                event.getHostName(),
                                event.getCorrelationKey(),
                                match.getEvidenceEvents()
                        );
                    }
                } else if ("SEQUENCE".equalsIgnoreCase(rule.getRuleType())) {
                    SequenceRuleEvaluator.SequenceMatchResult match = sequenceEvaluator.evaluate(rule, event);
                    if (match.isMatched()) {
                        alertService.createOrUpdateAlert(
                                rule,
                                null,
                                match.getSourceIp(),
                                event.getUsername(),
                                event.getHostName(),
                                match.getCorrelationKey(),
                                match.getEvidenceEvents()
                        );
                    }
                }
            } catch (Exception e) {
                log.error("Error evaluating rule {} for event {}: {}", rule.getCode(), event.getId(), e.getMessage(), e);
            }
        }
    }

    public void processEvents(List<SecurityEvent> events) {
        for (SecurityEvent event : events) {
            processEvent(event);
        }
    }
}
