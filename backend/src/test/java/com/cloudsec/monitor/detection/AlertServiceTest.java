package com.cloudsec.monitor.detection;

import com.cloudsec.monitor.event.SecurityEvent;
import com.cloudsec.monitor.event.SecurityEventRepository;
import com.cloudsec.monitor.incident.*;
import com.cloudsec.monitor.playbook.PlaybookService;
import com.cloudsec.monitor.user.Role;
import com.cloudsec.monitor.user.User;
import com.cloudsec.monitor.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AlertServiceTest {

    @Mock
    private AlertRepository alertRepository;

    @Mock
    private AlertEvidenceRepository evidenceRepository;

    @Mock
    private SecurityEventRepository securityEventRepository;

    @Mock
    private IncidentRepository incidentRepository;

    @Mock
    private IncidentEventRepository incidentEventRepository;

    @Mock
    private SlaPolicyService slaPolicyService;

    @Mock
    private SmartRoutingService smartRoutingService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private PlaybookService playbookService;

    private AlertService alertService;

    @BeforeEach
    void setUp() {
        alertService = new AlertService(
                alertRepository,
                evidenceRepository,
                securityEventRepository,
                incidentRepository,
                incidentEventRepository,
                slaPolicyService,
                smartRoutingService,
                userRepository,
                playbookService
        );
    }

    @Test
    @DisplayName("Escalating correlated incident from P3 to P2 recalculates slaDueAt to P2 SLA target (60m)")
    void escalatesPriorityFromP3ToP2AndRecalculatesSlaDueAt() {
        DetectionRule highRule = new DetectionRule();
        highRule.setCode("AUTH_BRUTE_TO_SUCCESS");
        highRule.setName("Successful Compromise After Brute Force");
        highRule.setSeverity("HIGH");
        highRule.setRuleType("SEQUENCE");

        SecurityEvent ev = new SecurityEvent();
        ev.setId(UUID.randomUUID());
        ev.setEventTimestamp(Instant.now());
        ev.setSource("SIMULATED");
        ev.setSourceIp("198.51.100.77");
        ev.setHostName("web-01");
        ev.setUsername("root");

        UUID existingIncidentId = UUID.randomUUID();
        Incident existingIncident = new Incident();
        existingIncident.setId(existingIncidentId);
        existingIncident.setCode("INC-2026-0101");
        existingIncident.setPriority(IncidentPriority.P3);
        existingIncident.setStatus(IncidentStatus.OPEN);
        existingIncident.setCreatedAt(Instant.now().minus(Duration.ofMinutes(2)));
        existingIncident.setSlaDueAt(Instant.now().plus(Duration.ofMinutes(238))); // P3 = 4h window

        Alert existingAlert = new Alert();
        existingAlert.setId(UUID.randomUUID());
        existingAlert.setIncidentId(existingIncidentId);

        when(alertRepository.findActiveByDedupKey(anyString())).thenReturn(Optional.empty());
        when(alertRepository.save(any(Alert.class))).thenAnswer(inv -> {
            Alert a = inv.getArgument(0);
            if (a.getId() == null) {
                a.setId(UUID.randomUUID());
            }
            return a;
        });
        when(alertRepository.findOpenAlertsForCorrelation("corr-1")).thenReturn(List.of(existingAlert));
        when(incidentRepository.findById(existingIncidentId)).thenReturn(Optional.of(existingIncident));
        when(incidentRepository.save(any(Incident.class))).thenAnswer(inv -> inv.getArgument(0));
        when(slaPolicyService.getPolicyOrThrow(IncidentPriority.P2))
                .thenReturn(new SlaPolicy(IncidentPriority.P2, 60, 25, 75));

        User admin = new User("admin@cloudsec.local", "hash", "SOC Admin", Role.ADMIN);
        when(userRepository.findByEmailIgnoreCase("admin@cloudsec.local")).thenReturn(Optional.of(admin));

        Alert created = alertService.createOrUpdateAlert(
                highRule,
                "198.51.100.77",
                "198.51.100.77",
                "root",
                "web-01",
                "corr-1",
                List.of(ev)
        );

        assertEquals("SIMULATED", created.getSource());
        assertEquals(IncidentPriority.P2, existingIncident.getPriority());
        long remainingMinutes = Duration.between(Instant.now(), existingIncident.getSlaDueAt()).toMinutes();
        assertTrue(remainingMinutes >= 58 && remainingMinutes <= 61,
                "Expected recalculated P2 SLA due ~60m ahead, got " + remainingMinutes + "m");

        ArgumentCaptor<IncidentEvent> eventCaptor = ArgumentCaptor.forClass(IncidentEvent.class);
        verify(incidentEventRepository, atLeastOnce()).save(eventCaptor.capture());
        assertTrue(eventCaptor.getAllValues().stream()
                .anyMatch(e -> "INCIDENT_PRIORITY_ESCALATED".equals(e.getType())));
    }
}
