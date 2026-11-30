package com.cloudsec.monitor.detection;

import com.cloudsec.monitor.event.SecurityEvent;
import com.cloudsec.monitor.event.SecurityEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

@Component
public class ThresholdRuleEvaluator {

    private static final Logger log = LoggerFactory.getLogger(ThresholdRuleEvaluator.class);

    private final SecurityEventRepository eventRepository;

    public ThresholdRuleEvaluator(SecurityEventRepository eventRepository) {
        this.eventRepository = eventRepository;
    }

    public static class MatchResult {
        private final boolean matched;
        private final DetectionRule rule;
        private final String groupKey;
        private final List<SecurityEvent> evidenceEvents;

        public MatchResult(boolean matched, DetectionRule rule, String groupKey, List<SecurityEvent> evidenceEvents) {
            this.matched = matched;
            this.rule = rule;
            this.groupKey = groupKey;
            this.evidenceEvents = evidenceEvents;
        }

        public boolean isMatched() {
            return matched;
        }

        public DetectionRule getRule() {
            return rule;
        }

        public String getGroupKey() {
            return groupKey;
        }

        public List<SecurityEvent> getEvidenceEvents() {
            return evidenceEvents;
        }
    }

    public MatchResult evaluate(DetectionRule rule, SecurityEvent currentEvent) {
        if (!rule.isEnabled() || !"THRESHOLD".equalsIgnoreCase(rule.getRuleType())) {
            return new MatchResult(false, rule, null, List.of());
        }

        if (rule.getMatchEventType() != null && !rule.getMatchEventType().equalsIgnoreCase(currentEvent.getEventType())) {
            return new MatchResult(false, rule, null, List.of());
        }

        String groupField = rule.getGroupByField();
        String groupKey;
        List<SecurityEvent> matchingEvents;
        Instant windowStart = currentEvent.getEventTimestamp().minusSeconds(rule.getTimeWindowSeconds());

        if ("source_ip".equalsIgnoreCase(groupField)) {
            if (currentEvent.getSourceIp() == null || currentEvent.getSourceIp().isBlank()) {
                return new MatchResult(false, rule, null, List.of());
            }
            groupKey = currentEvent.getSourceIp().trim();
            matchingEvents = eventRepository.findBySourceIpAndEventTypeAndWindow(
                    groupKey,
                    rule.getMatchEventType(),
                    windowStart
            );
        } else if ("username".equalsIgnoreCase(groupField)) {
            if (currentEvent.getUsername() == null || currentEvent.getUsername().isBlank()) {
                return new MatchResult(false, rule, null, List.of());
            }
            groupKey = currentEvent.getUsername().trim();
            matchingEvents = eventRepository.findByUsernameAndEventTypeAndWindow(
                    groupKey,
                    rule.getMatchEventType(),
                    windowStart
            );
        } else {
            return new MatchResult(false, rule, null, List.of());
        }

        int threshold = rule.getThresholdCount() != null ? rule.getThresholdCount() : 5;
        if (matchingEvents.size() >= threshold) {
            log.info("Threshold rule {} fired for {}: {} occurrences in {}s window (threshold={})",
                    rule.getCode(), groupKey, matchingEvents.size(), rule.getTimeWindowSeconds(), threshold);
            return new MatchResult(true, rule, groupKey, matchingEvents);
        }

        return new MatchResult(false, rule, groupKey, List.of());
    }
}
