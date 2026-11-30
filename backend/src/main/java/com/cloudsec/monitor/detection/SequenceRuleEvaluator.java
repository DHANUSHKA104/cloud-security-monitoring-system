package com.cloudsec.monitor.detection;

import com.cloudsec.monitor.event.SecurityEvent;
import com.cloudsec.monitor.event.SecurityEventRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Component
public class SequenceRuleEvaluator {

    private static final Logger log = LoggerFactory.getLogger(SequenceRuleEvaluator.class);

    private final SequenceTrackingRepository sequenceRepository;
    private final SecurityEventRepository eventRepository;
    private final ObjectMapper objectMapper;

    public SequenceRuleEvaluator(
            SequenceTrackingRepository sequenceRepository,
            SecurityEventRepository eventRepository,
            ObjectMapper objectMapper
    ) {
        this.sequenceRepository = sequenceRepository;
        this.eventRepository = eventRepository;
        this.objectMapper = objectMapper;
    }

    public static class SequenceMatchResult {
        private final boolean matched;
        private final DetectionRule rule;
        private final String correlationKey;
        private final String sourceIp;
        private final List<SecurityEvent> evidenceEvents;

        public SequenceMatchResult(boolean matched, DetectionRule rule, String correlationKey, String sourceIp, List<SecurityEvent> evidenceEvents) {
            this.matched = matched;
            this.rule = rule;
            this.correlationKey = correlationKey;
            this.sourceIp = sourceIp;
            this.evidenceEvents = evidenceEvents;
        }

        public boolean isMatched() {
            return matched;
        }

        public DetectionRule getRule() {
            return rule;
        }

        public String getCorrelationKey() {
            return correlationKey;
        }

        public String getSourceIp() {
            return sourceIp;
        }

        public List<SecurityEvent> getEvidenceEvents() {
            return evidenceEvents;
        }
    }

    @Transactional
    public SequenceMatchResult evaluate(DetectionRule rule, SecurityEvent currentEvent) {
        if (!rule.isEnabled() || !"SEQUENCE".equalsIgnoreCase(rule.getRuleType())) {
            return new SequenceMatchResult(false, rule, null, null, List.of());
        }

        String correlationKey = currentEvent.getCorrelationKey();
        if (correlationKey == null || correlationKey.isBlank()) {
            return new SequenceMatchResult(false, rule, null, null, List.of());
        }

        Instant eventTime = currentEvent.getEventTimestamp();
        Optional<SequenceTrackingInstance> optInstance = sequenceRepository.findForUpdate(rule.getId(), correlationKey);
        SequenceTrackingInstance instance = optInstance.orElse(null);

        // Check expiry
        if (instance != null && instance.getExpiresAt().isBefore(eventTime)) {
            sequenceRepository.delete(instance);
            instance = null;
        }

        if (instance == null) {
            // Stage 1 check: AUTH_LOGIN_FAILED
            if ("AUTH_LOGIN_FAILED".equalsIgnoreCase(currentEvent.getEventType())) {
                Instant stage1WindowStart = eventTime.minusSeconds(120);
                List<SecurityEvent> recentFailures = eventRepository.findByCorrelationKeyAndWindow(correlationKey, stage1WindowStart);

                // Filter to failures
                List<SecurityEvent> failedEvents = new ArrayList<>();
                for (SecurityEvent ev : recentFailures) {
                    if ("AUTH_LOGIN_FAILED".equalsIgnoreCase(ev.getEventType())) {
                        failedEvents.add(ev);
                    }
                }

                if (failedEvents.size() >= 5) {
                    // Stage 1 threshold met! Advance immediately to waiting for Stage 2
                    SequenceTrackingInstance newInst = new SequenceTrackingInstance();
                    newInst.setRule(rule);
                    newInst.setCorrelationKey(correlationKey);
                    newInst.setCurrentStage(2);
                    newInst.setCurrentStageCount(failedEvents.size());
                    newInst.setStageStartedAt(eventTime);
                    newInst.setLastSourceIp(currentEvent.getSourceIp());
                    newInst.setLastEventTimestamp(eventTime);
                    newInst.setExpiresAt(eventTime.plusSeconds(300));

                    List<UUID> matchedIds = new ArrayList<>();
                    for (SecurityEvent ev : failedEvents) {
                        matchedIds.add(ev.getId());
                    }
                    newInst.setMatchedEventIds(serializeIds(matchedIds));
                    sequenceRepository.save(newInst);
                    log.info("Rule {} advanced to Stage 2 for correlation key {}", rule.getCode(), correlationKey);
                } else {
                    // Track Stage 1 in progress
                    SequenceTrackingInstance newInst = new SequenceTrackingInstance();
                    newInst.setRule(rule);
                    newInst.setCorrelationKey(correlationKey);
                    newInst.setCurrentStage(1);
                    newInst.setCurrentStageCount(failedEvents.size());
                    newInst.setStageStartedAt(eventTime);
                    newInst.setLastSourceIp(currentEvent.getSourceIp());
                    newInst.setLastEventTimestamp(eventTime);
                    newInst.setExpiresAt(eventTime.plusSeconds(120));
                    newInst.setMatchedEventIds(serializeIds(List.of(currentEvent.getId())));
                    sequenceRepository.save(newInst);
                }
            }
            return new SequenceMatchResult(false, rule, correlationKey, currentEvent.getSourceIp(), List.of());
        }

        // Instance exists and is active
        int currentStage = instance.getCurrentStage();

        if (currentStage == 1) {
            if ("AUTH_LOGIN_FAILED".equalsIgnoreCase(currentEvent.getEventType())) {
                Instant stage1WindowStart = eventTime.minusSeconds(120);
                List<SecurityEvent> recentFailures = eventRepository.findByCorrelationKeyAndWindow(correlationKey, stage1WindowStart);
                List<SecurityEvent> failedEvents = new ArrayList<>();
                for (SecurityEvent ev : recentFailures) {
                    if ("AUTH_LOGIN_FAILED".equalsIgnoreCase(ev.getEventType())) {
                        failedEvents.add(ev);
                    }
                }

                if (failedEvents.size() >= 5) {
                    instance.setCurrentStage(2);
                    instance.setCurrentStageCount(failedEvents.size());
                    instance.setStageStartedAt(eventTime);
                    instance.setLastEventTimestamp(eventTime);
                    instance.setExpiresAt(eventTime.plusSeconds(300));
                    if (currentEvent.getSourceIp() != null) {
                        instance.setLastSourceIp(currentEvent.getSourceIp());
                    }
                    List<UUID> matchedIds = new ArrayList<>();
                    for (SecurityEvent ev : failedEvents) {
                        matchedIds.add(ev.getId());
                    }
                    instance.setMatchedEventIds(serializeIds(matchedIds));
                    sequenceRepository.save(instance);
                    log.info("Rule {} advanced to Stage 2 for correlation key {}", rule.getCode(), correlationKey);
                } else {
                    instance.setCurrentStageCount(failedEvents.size());
                    instance.setLastEventTimestamp(eventTime);
                    sequenceRepository.save(instance);
                }
            }
            return new SequenceMatchResult(false, rule, correlationKey, instance.getLastSourceIp(), List.of());
        }

        if (currentStage == 2) {
            if ("AUTH_LOGIN_SUCCESS".equalsIgnoreCase(currentEvent.getEventType())) {
                // Stage 2 matched! Advance to Stage 3
                instance.setCurrentStage(3);
                instance.setCurrentStageCount(1);
                instance.setStageStartedAt(eventTime);
                instance.setLastEventTimestamp(eventTime);
                instance.setExpiresAt(eventTime.plusSeconds(300));
                if (currentEvent.getSourceIp() != null) {
                    instance.setLastSourceIp(currentEvent.getSourceIp());
                }

                List<UUID> ids = deserializeIds(instance.getMatchedEventIds());
                ids.add(currentEvent.getId());
                instance.setMatchedEventIds(serializeIds(ids));
                sequenceRepository.save(instance);
                log.info("Rule {} advanced to Stage 3 for correlation key {}", rule.getCode(), correlationKey);
            }
            return new SequenceMatchResult(false, rule, correlationKey, instance.getLastSourceIp(), List.of());
        }

        if (currentStage == 3) {
            if ("PRIVILEGE_ELEVATION".equalsIgnoreCase(currentEvent.getEventType())) {
                // FULL SEQUENCE COMPLETED!
                log.warn("Account Takeover Sequence rule {} FULLY MATCHED for {}!", rule.getCode(), correlationKey);
                List<UUID> ids = deserializeIds(instance.getMatchedEventIds());
                ids.add(currentEvent.getId());

                String attackerIp = instance.getLastSourceIp();
                if (attackerIp == null && currentEvent.getSourceIp() != null) {
                    attackerIp = currentEvent.getSourceIp();
                }

                // Delete sequence instance so future attacks can be tracked fresh
                sequenceRepository.delete(instance);

                // Fetch evidence events
                List<SecurityEvent> evidenceEvents = eventRepository.findAllById(ids);
                return new SequenceMatchResult(true, rule, correlationKey, attackerIp, evidenceEvents);
            }
        }

        return new SequenceMatchResult(false, rule, correlationKey, instance.getLastSourceIp(), List.of());
    }

    private String serializeIds(List<UUID> ids) {
        try {
            return objectMapper.writeValueAsString(ids);
        } catch (Exception e) {
            return "[]";
        }
    }

    @Scheduled(fixedRate = 60000)
    @Transactional
    public void cleanupExpiredTrackers() {
        try {
            int deleted = sequenceRepository.deleteExpired(Instant.now());
            if (deleted > 0) {
                log.info("Cleaned up {} expired sequence tracking instance(s)", deleted);
            }
        } catch (Exception e) {
            log.debug("Sequence tracker cleanup skipped: {}", e.getMessage());
        }
    }

    private List<UUID> deserializeIds(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<List<UUID>>() {});
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }
}
