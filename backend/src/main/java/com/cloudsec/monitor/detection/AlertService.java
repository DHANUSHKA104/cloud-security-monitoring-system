package com.cloudsec.monitor.detection;

import com.cloudsec.monitor.event.SecurityEvent;
import com.cloudsec.monitor.event.SecurityEventRepository;
import com.cloudsec.monitor.incident.*;
import com.cloudsec.monitor.playbook.PlaybookService;
import com.cloudsec.monitor.user.Role;
import com.cloudsec.monitor.user.User;
import com.cloudsec.monitor.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.Year;
import java.util.*;

@Service
public class AlertService {

    private static final Logger log = LoggerFactory.getLogger(AlertService.class);
    public static final int MAX_EVIDENCE_PER_ALERT = 40; // First 20 + latest 20

    private final AlertRepository alertRepository;
    private final AlertEvidenceRepository evidenceRepository;
    private final SecurityEventRepository securityEventRepository;
    private final IncidentRepository incidentRepository;
    private final IncidentEventRepository incidentEventRepository;
    private final SlaPolicyService slaPolicyService;
    private final SmartRoutingService smartRoutingService;
    private final UserRepository userRepository;
    private final PlaybookService playbookService;

    public AlertService(
            AlertRepository alertRepository,
            AlertEvidenceRepository evidenceRepository,
            SecurityEventRepository securityEventRepository,
            IncidentRepository incidentRepository,
            IncidentEventRepository incidentEventRepository,
            SlaPolicyService slaPolicyService,
            SmartRoutingService smartRoutingService,
            UserRepository userRepository,
            PlaybookService playbookService
    ) {
        this.alertRepository = alertRepository;
        this.evidenceRepository = evidenceRepository;
        this.securityEventRepository = securityEventRepository;
        this.incidentRepository = incidentRepository;
        this.incidentEventRepository = incidentEventRepository;
        this.slaPolicyService = slaPolicyService;
        this.smartRoutingService = smartRoutingService;
        this.userRepository = userRepository;
        this.playbookService = playbookService;
    }

    public static String computeSha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) hexString.append('0');
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (Exception e) {
            return UUID.nameUUIDFromBytes(input.getBytes(StandardCharsets.UTF_8)).toString().replace("-", "");
        }
    }

    @Transactional
    public Alert createOrUpdateAlert(
            DetectionRule rule,
            String groupKey,
            String sourceIp,
            String username,
            String hostName,
            String correlationKey,
            List<SecurityEvent> evidenceEvents
    ) {
        String dedupRaw = rule.getCode() + ":" + (groupKey != null ? groupKey : correlationKey);
        String dedupKey = computeSha256(dedupRaw);

        Optional<Alert> existingOpt = alertRepository.findActiveByDedupKey(dedupKey);
        Instant now = Instant.now();
        Instant eventTime = (!evidenceEvents.isEmpty())
                ? evidenceEvents.get(evidenceEvents.size() - 1).getEventTimestamp()
                : now;

        if (existingOpt.isPresent()) {
            Alert existing = existingOpt.get();
            existing.setLastSeenAt(eventTime);
            if (sourceIp != null && existing.getSourceIp() == null) {
                existing.setSourceIp(sourceIp);
            }
            if ("SIMULATED".equalsIgnoreCase(resolveSource(evidenceEvents))) {
                existing.setSource("SIMULATED");
            }

            // Append bounded evidence (first 20 + latest 20 = max 40 rows per alert)
            attachBoundedEvidence(existing, evidenceEvents, rule.getName());

            // Derive exact eventCount from SQL count query rather than blindly +1
            long realCount = computeExactEventCount(rule, groupKey, correlationKey, existing.getFirstSeenAt());
            existing.setEventCount((int) Math.max(realCount, evidenceRepository.countByAlertId(existing.getId())));

            Alert saved = alertRepository.save(existing);
            log.info("Deduplicated active alert {} (count={})", saved.getId(), saved.getEventCount());
            return saved;
        }

        // Create fresh alert
        Alert alert = new Alert();
        alert.setRule(rule);
        alert.setTitle(rule.getName() + " on " + hostName);
        alert.setSeverity(rule.getSeverity());
        alert.setStatus("NEW");
        alert.setSource(resolveSource(evidenceEvents));
        alert.setSourceIp(sourceIp);
        alert.setUsername(username);
        alert.setHostName(hostName);
        alert.setCorrelationKey(correlationKey);
        alert.setFirstSeenAt(evidenceEvents.isEmpty() ? now : evidenceEvents.get(0).getEventTimestamp());
        alert.setLastSeenAt(eventTime);
        alert.setDedupKey(dedupKey);
        alert.setEventCount(Math.max(evidenceEvents.size(), 1));

        Alert savedAlert = alertRepository.save(alert);
        attachBoundedEvidence(savedAlert, evidenceEvents, rule.getCode());

        long realCount = computeExactEventCount(rule, groupKey, correlationKey, savedAlert.getFirstSeenAt());
        if (realCount > savedAlert.getEventCount()) {
            savedAlert.setEventCount((int) realCount);
            savedAlert = alertRepository.save(savedAlert);
        }

        // Correlate with existing open incident or create a new incident + run Playbook automation
        List<Alert> openAlerts = alertRepository.findOpenAlertsForCorrelation(correlationKey);
        UUID targetIncidentId = null;
        for (Alert a : openAlerts) {
            if (a.getIncidentId() != null && !a.getId().equals(savedAlert.getId())) {
                targetIncidentId = a.getIncidentId();
                break;
            }
        }

        User systemUser = resolveSystemUser();
        Incident linkedIncident;

        if (targetIncidentId != null) {
            linkedIncident = incidentRepository.findById(targetIncidentId).orElse(null);
            if (linkedIncident != null) {
                savedAlert.setIncidentId(linkedIncident.getId());
                savedAlert = alertRepository.save(savedAlert);

                // Escalate priority if sequence takeover fired on existing brute-force incident
                if ("HIGH".equalsIgnoreCase(rule.getSeverity())
                        && linkedIncident.getPriority().ordinal() > IncidentPriority.P2.ordinal()) {
                    IncidentPriority previousPriority = linkedIncident.getPriority();
                    linkedIncident.setPriority(IncidentPriority.P2);
                    SlaPolicy p2Policy = slaPolicyService.getPolicyOrThrow(IncidentPriority.P2);
                    Instant escalatedDue = Instant.now().plus(Duration.ofMinutes(p2Policy.getResolveMinutes()));
                    if (linkedIncident.getSlaDueAt() == null || escalatedDue.isBefore(linkedIncident.getSlaDueAt())) {
                        linkedIncident.setSlaDueAt(escalatedDue);
                    }
                    linkedIncident = incidentRepository.save(linkedIncident);
                    incidentEventRepository.save(new IncidentEvent(
                            linkedIncident,
                            "INCIDENT_PRIORITY_ESCALATED",
                            systemUser,
                            String.format("{\"from\":\"%s\",\"to\":\"P2\",\"ruleCode\":\"%s\",\"slaMinutes\":%d}",
                                    previousPriority.name(), rule.getCode(), p2Policy.getResolveMinutes())
                    ));
                }

                // Trigger playbook automated actions via the linked incident's playbook
                playbookService.executeAutomatedStepsForIncident(
                        linkedIncident, sourceIp, rule.getCode(), rule.getName(), systemUser
                );
                log.info("Linked alert {} to existing incident {} and executed playbook automation",
                        savedAlert.getId(), linkedIncident.getCode());
            }
        } else {
            linkedIncident = createIncidentForAlert(savedAlert, rule, sourceIp, systemUser);
            savedAlert.setIncidentId(linkedIncident.getId());
            savedAlert = alertRepository.save(savedAlert);
            log.info("Provisioned incident {} for alert {} via playbook automation", linkedIncident.getCode(), savedAlert.getId());
        }

        return savedAlert;
    }

    private long computeExactEventCount(DetectionRule rule, String groupKey, String correlationKey, Instant since) {
        if ("THRESHOLD".equalsIgnoreCase(rule.getRuleType()) && groupKey != null && rule.getMatchEventType() != null) {
            if ("source_ip".equalsIgnoreCase(rule.getGroupByField())) {
                return securityEventRepository.countMatchingBySourceIpSince(groupKey, rule.getMatchEventType(), since);
            } else if ("username".equalsIgnoreCase(rule.getGroupByField())) {
                return securityEventRepository.countMatchingByUsernameSince(groupKey, rule.getMatchEventType(), since);
            }
        }
        return securityEventRepository.countByCorrelationKeySince(correlationKey, since);
    }

    private void attachBoundedEvidence(Alert alert, List<SecurityEvent> candidates, String label) {
        if (candidates == null || candidates.isEmpty()) return;

        // First 20 + last 20 cap across candidate list
        List<SecurityEvent> bounded = new ArrayList<>();
        if (candidates.size() <= MAX_EVIDENCE_PER_ALERT) {
            bounded.addAll(candidates);
        } else {
            bounded.addAll(candidates.subList(0, 20));
            bounded.addAll(candidates.subList(candidates.size() - 20, candidates.size()));
        }

        List<AlertEvidence> existing = evidenceRepository.findByAlertIdOrderByStepOrderAsc(alert.getId());
        int nextOrder = existing.size() + 1;

        for (SecurityEvent ev : bounded) {
            if (evidenceRepository.countByAlertId(alert.getId()) >= MAX_EVIDENCE_PER_ALERT) {
                // Replace the middle/oldest trailing entry above index 20 so first 20 + latest 20 stay fresh
                List<AlertEvidence> current = evidenceRepository.findByAlertIdOrderByStepOrderAsc(alert.getId());
                if (current.size() >= MAX_EVIDENCE_PER_ALERT && current.size() > 20) {
                    evidenceRepository.delete(current.get(20));
                    evidenceRepository.flush();
                } else {
                    break;
                }
            }
            if (!evidenceRepository.existsByAlertIdAndEventId(alert.getId(), ev.getId())) {
                evidenceRepository.save(new AlertEvidence(
                        alert, ev, nextOrder++, "Telemetry evidence for " + label
                ));
            }
        }
    }

    private User resolveSystemUser() {
        return userRepository.findByEmailIgnoreCase("admin@cloudsec.local")
                .or(() -> userRepository.findAll().stream().filter(u -> u.getRole() == Role.ADMIN && u.isActive()).findFirst())
                .orElse(null);
    }

    private String resolveSource(List<SecurityEvent> events) {
        if (events == null || events.isEmpty()) {
            return "AGENT";
        }
        for (SecurityEvent ev : events) {
            if ("SIMULATED".equalsIgnoreCase(ev.getSource())) {
                return "SIMULATED";
            }
        }
        String first = events.get(0).getSource();
        return (first != null && !first.isBlank()) ? first.trim().toUpperCase() : "AGENT";
    }

    private Incident createIncidentForAlert(Alert alert, DetectionRule rule, String attackerIp, User systemUser) {
        long nextSeq = incidentRepository.getNextIncidentCodeSeq();
        int currentYear = Year.now().getValue();
        String code = String.format("INC-%d-%04d", currentYear, nextSeq);

        IncidentPriority priority = switch (alert.getSeverity().toUpperCase()) {
            case "CRITICAL" -> IncidentPriority.P1;
            case "HIGH" -> IncidentPriority.P2;
            case "MEDIUM" -> IncidentPriority.P3;
            default -> IncidentPriority.P4;
        };

        SlaPolicy slaPolicy = slaPolicyService.getPolicyOrThrow(priority);
        Instant slaDueAt = Instant.now().plus(Duration.ofMinutes(slaPolicy.getResolveMinutes()));

        String category = "AUTH_ATTACK";
        if (rule.getCode().contains("TAKEOVER") || rule.getCode().contains("PRIVILEGE")) {
            category = "NETWORK_INTRUSION";
        }

        SmartRoutingService.RoutingResult routing = smartRoutingService.routeIncident(
                category,
                priority,
                slaPolicy.getResolveMinutes(),
                null
        );

        Incident incident = new Incident();
        incident.setCode(code);
        incident.setTitle("[SIEM Alert] " + alert.getTitle());
        incident.setDescription("Automated SIEM incident created by detection rule: " + rule.getName() +
                "\nMITRE ATT&CK Technique: " + rule.getMitreTechnique() +
                "\nTarget Host: " + alert.getHostName() +
                "\nTarget User: " + (alert.getUsername() != null ? alert.getUsername() : "N/A") +
                "\nAttacker Source IP: " + (attackerIp != null ? attackerIp : "Local/Unknown"));
        incident.setPriority(priority);
        incident.setStatus(IncidentStatus.OPEN);
        incident.setCategory(category);
        incident.setCreatedBy(systemUser);
        incident.setAssignee(routing.winner());
        incident.setAssignmentExplanation(routing.explanationJson());
        incident.setSlaDueAt(slaDueAt);
        incident.setCreatedAt(Instant.now());

        Incident savedIncident = incidentRepository.save(incident);

        incidentEventRepository.save(new IncidentEvent(
                savedIncident,
                "INCIDENT_CREATED_FROM_SIEM_ALERT",
                systemUser,
                "{\"alertId\": \"" + alert.getId() + "\", \"ruleCode\": \"" + rule.getCode() + "\"}"
        ));

        if (savedIncident.getAssignee() == null) {
            incidentEventRepository.save(new IncidentEvent(
                    savedIncident,
                    "AUTO_ASSIGN_SKIPPED",
                    systemUser,
                    "{\"reason\": \"No active analysts scheduled or available; incident left unassigned.\"}"
            ));
        }

        // Execute automated response playbook steps (ACTION_AUTO_ASSIGN, ACTION_AUTO_BLOCK_IP)
        try {
            playbookService.executeAutomatedStepsForIncident(
                    savedIncident, attackerIp, rule.getCode(), rule.getName(), systemUser
            );
        } catch (Exception e) {
            log.warn("Playbook auto-steps failed gracefully: {}", e.getMessage());
        }

        return savedIncident;
    }
}
