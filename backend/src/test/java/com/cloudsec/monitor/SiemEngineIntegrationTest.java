package com.cloudsec.monitor;

import com.cloudsec.monitor.agent.Agent;
import com.cloudsec.monitor.agent.AgentService;
import com.cloudsec.monitor.agent.dto.PackageReportDto;
import com.cloudsec.monitor.blocklist.IpAllowlist;
import com.cloudsec.monitor.blocklist.IpBlocklist;
import com.cloudsec.monitor.blocklist.IpBlocklistService;
import com.cloudsec.monitor.detection.Alert;
import com.cloudsec.monitor.detection.AlertRepository;
import com.cloudsec.monitor.event.EventIngestionService;
import com.cloudsec.monitor.event.SecurityEvent;
import com.cloudsec.monitor.event.SecurityEventRepository;
import com.cloudsec.monitor.event.dto.SecurityEventDto;
import com.cloudsec.monitor.incident.Incident;
import com.cloudsec.monitor.incident.IncidentPriority;
import com.cloudsec.monitor.incident.IncidentRepository;
import com.cloudsec.monitor.incident.IncidentStatus;
import com.cloudsec.monitor.playbook.IncidentPlaybookExecution;
import com.cloudsec.monitor.playbook.IncidentPlaybookExecutionRepository;
import com.cloudsec.monitor.security.JwtService;
import com.cloudsec.monitor.user.Role;
import com.cloudsec.monitor.user.User;
import com.cloudsec.monitor.user.UserRepository;
import com.cloudsec.monitor.vulnerability.VulnerabilityFinding;
import com.cloudsec.monitor.vulnerability.VulnerabilityFindingRepository;
import com.cloudsec.monitor.vulnerability.VulnerabilityScannerService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class SiemEngineIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private IncidentRepository incidentRepository;
    @Autowired private IpBlocklistService ipBlocklistService;
    @Autowired private EventIngestionService eventIngestionService;
    @Autowired private SecurityEventRepository securityEventRepository;
    @Autowired private AlertRepository alertRepository;
    @Autowired private IncidentPlaybookExecutionRepository executionRepository;
    @Autowired private AgentService agentService;
    @Autowired private VulnerabilityScannerService scannerService;
    @Autowired private VulnerabilityFindingRepository findingRepository;

    private User adminUser;
    private User analystUser;
    private User otherAnalystUser;
    private User viewerUser;

    private String adminToken;
    private String analystToken;
    private String otherAnalystToken;
    private String viewerToken;

    private final List<String> tempIpsToUnblock = new ArrayList<>();
    private UUID tempAllowlistId;
    private Incident tempIncident;

    @BeforeEach
    void setupUsers() {
        adminUser = ensureUser("siem_test_admin@cloudsec.local", "SIEM Test Admin", Role.ADMIN);
        analystUser = ensureUser("siem_test_analyst1@cloudsec.local", "SIEM Analyst One", Role.ANALYST);
        otherAnalystUser = ensureUser("siem_test_analyst2@cloudsec.local", "SIEM Analyst Two", Role.ANALYST);
        viewerUser = ensureUser("siem_test_viewer@cloudsec.local", "SIEM Viewer", Role.VIEWER);

        adminToken = jwtService.generateAccessToken(adminUser.getId(), adminUser.getEmail(), Role.ADMIN);
        analystToken = jwtService.generateAccessToken(analystUser.getId(), analystUser.getEmail(), Role.ANALYST);
        otherAnalystToken = jwtService.generateAccessToken(otherAnalystUser.getId(), otherAnalystUser.getEmail(), Role.ANALYST);
        viewerToken = jwtService.generateAccessToken(viewerUser.getId(), viewerUser.getEmail(), Role.VIEWER);

        long seq = incidentRepository.getNextIncidentCodeSeq();
        Incident inc = new Incident(
                "INC-2026-9" + String.format("%03d", seq % 1000),
                "Integration Test Report Incident",
                "Test description with unicode Ümlaut €",
                IncidentPriority.P2,
                IncidentStatus.OPEN,
                "AUTH_ATTACK",
                null,
                analystUser,
                Instant.now().plus(Duration.ofHours(2)),
                null,
                70
        );
        inc.setAssignee(analystUser);
        tempIncident = incidentRepository.save(inc);
    }

    @AfterEach
    void cleanup() {
        for (String ip : tempIpsToUnblock) {
            ipBlocklistService.unblockIp(ip);
        }
        if (tempAllowlistId != null) {
            try { ipBlocklistService.removeAllowlistCidr(tempAllowlistId); } catch (Exception ignored) {}
        }
    }

    private User ensureUser(String email, String name, Role role) {
        return userRepository.findByEmailIgnoreCase(email).map(u -> {
            if (!u.isActive()) {
                u.setActive(true);
                return userRepository.save(u);
            }
            return u;
        }).orElseGet(() ->
                userRepository.save(new User(email, passwordEncoder.encode("TestSeed@Only#99!"), name, "SOC", role))
        );
    }

    @Test
    void testRbacMatrixAndIdorProtection() throws Exception {
        // 1. Unauthenticated cannot read events or agents
        mockMvc.perform(get("/api/events")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/agents")).andExpect(status().isUnauthorized());

        // 2. VIEWER receives 403 on admin endpoints, unblock, report PDF/CSV, and scan
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/blocklist/198.51.100.50").header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/blocklist").header("Authorization", "Bearer " + viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ip\":\"198.51.100.50\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/vulnerabilities/scan").header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/reports/incident/" + tempIncident.getId() + "/pdf")
                        .header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isForbidden());

        // 3. IDOR check: unrelated ANALYST gets 403 on another analyst's incident PDF/CSV
        mockMvc.perform(get("/api/reports/incident/" + tempIncident.getId() + "/pdf")
                        .header("Authorization", "Bearer " + otherAnalystToken))
                .andExpect(status().isForbidden());

        // 4. Assigned ANALYST gets 200 & valid %PDF; CSV starts with UTF-8 BOM
        MvcResult pdfRes = mockMvc.perform(get("/api/reports/incident/" + tempIncident.getId() + "/pdf")
                        .header("Authorization", "Bearer " + analystToken))
                .andExpect(status().isOk())
                .andReturn();
        byte[] pdfBytes = pdfRes.getResponse().getContentAsByteArray();
        assertTrue(pdfBytes.length > 500 && new String(pdfBytes, 0, 4).equals("%PDF"));

        MvcResult csvRes = mockMvc.perform(get("/api/reports/incident/" + tempIncident.getId() + "/csv")
                        .header("Authorization", "Bearer " + analystToken))
                .andExpect(status().isOk())
                .andReturn();
        byte[] csvBytes = csvRes.getResponse().getContentAsByteArray();
        assertEquals((byte) 0xEF, csvBytes[0]);
        assertEquals((byte) 0xBB, csvBytes[1]);
        assertEquals((byte) 0xBF, csvBytes[2]);

        // 5. RoleHierarchy check: ADMIN can access ANALYST-scoped endpoints (e.g. reading user risk) and Log Explorer search
        mockMvc.perform(get("/api/risk/users/" + viewerUser.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/events?page=0&size=20")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
        mockMvc.perform(get("/api/events?q=Failed&severity=MEDIUM")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void testIpBlocklistFilterSpoofingDefenseAndAllowlist() throws Exception {
        String testIp = "198.51.100.77";
        tempIpsToUnblock.add(testIp);

        // Blocking same IP twice must upsert without error
        IpBlocklist first = ipBlocklistService.blockIp(testIp, "TEST", "First block", Duration.ofHours(1));
        IpBlocklist second = ipBlocklistService.blockIp("::ffff:" + testIp, "TEST", "Second normalized block", Duration.ofHours(2));
        assertNotNull(first);
        assertNotNull(second);
        assertEquals(testIp, second.getIpAddress());

        // Spoofed X-Forwarded-For from 127.0.0.1 is IGNORED when trust-forwarded-for=false
        mockMvc.perform(post("/api/auth/login")
                        .header("X-Forwarded-For", testIp)
                        .with(req -> { req.setRemoteAddr("127.0.0.1"); return req; })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@cloudsec.local\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        // Actual remoteAddr (or IPv4-mapped IPv6) from blocked IP is dropped BEFORE Spring Security with 403 IP_BLOCKED
        mockMvc.perform(post("/api/auth/login")
                        .with(req -> { req.setRemoteAddr("::ffff:" + testIp); return req; })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@cloudsec.local\",\"password\":\"anything\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("IP_BLOCKED"));

        // Allowlist CIDR immunity check
        IpAllowlist allow = ipBlocklistService.addAllowlistCidr("10.99.0.0/16", "Test Safe Subnet", adminUser.getId());
        tempAllowlistId = allow.getId();
        assertNull(ipBlocklistService.blockIp("10.99.12.34", "TEST", "Should skip", Duration.ofHours(1)));
    }

    @Test
    void testIngestionIdempotencySequenceTakeoverAndPlaybookQuarantine() {
        String host = "test-host-" + UUID.randomUUID().toString().substring(0, 8);
        String user = "takeover_<img src=x onerror=alert(1)>";
        String attackerIp = "198.51.100." + (100 + new Random().nextInt(140));
        tempIpsToUnblock.add(attackerIp);

        // 1. Idempotency test
        UUID dupId = UUID.randomUUID();
        SecurityEventDto dto = new SecurityEventDto();
        dto.setId(dupId);
        dto.setEventType("AUTH_LOGIN_FAILED");
        dto.setSource("LINUX_AUTH_LOG");
        dto.setSeverity("MEDIUM");
        dto.setSourceIp(attackerIp);
        dto.setUsername(user);
        dto.setHostName(host);
        dto.setEventTimestamp(Instant.now());
        dto.setRawPayload("{\"msg\":\"Failed password attempt 1\"}");

        eventIngestionService.ingestEvent(dto);
        eventIngestionService.ingestEvent(dto); // Duplicate ID must be ignored via ON CONFLICT DO NOTHING
        assertEquals(1, securityEventRepository.countByCorrelationKeySince(user + "@" + host, Instant.now().minusSeconds(60)));

        // 2. Remaining 4 failed logins -> threshold fires -> Incident -> Playbook PB-AUTH-01 -> IP blocked
        for (int i = 2; i <= 5; i++) {
            SecurityEventDto failDto = new SecurityEventDto();
            failDto.setId(UUID.randomUUID());
            failDto.setEventType("AUTH_LOGIN_FAILED");
            failDto.setSource("LINUX_AUTH_LOG");
            failDto.setSeverity("MEDIUM");
            failDto.setSourceIp(attackerIp);
            failDto.setUsername(user);
            failDto.setHostName(host);
            failDto.setEventTimestamp(Instant.now());
            failDto.setRawPayload("{\"attempt\":" + i + "}");
            eventIngestionService.ingestEvent(failDto);
        }

        // Playbook ACTION_AUTO_BLOCK_IP must have quarantined attackerIp
        assertTrue(ipBlocklistService.isBlocked(attackerIp),
                "Playbook PB-AUTH-01 ACTION_AUTO_BLOCK_IP should have quarantined " + attackerIp);

        // 3. Stage 2 & Stage 3 (Login success + sudo with null sourceIp) -> Sequence Takeover fires
        SecurityEventDto succDto = new SecurityEventDto();
        succDto.setId(UUID.randomUUID());
        succDto.setEventType("AUTH_LOGIN_SUCCESS");
        succDto.setSource("LINUX_AUTH_LOG");
        succDto.setSeverity("INFO");
        succDto.setSourceIp(attackerIp);
        succDto.setUsername(user);
        succDto.setHostName(host);
        succDto.setEventTimestamp(Instant.now());
        SecurityEvent savedSucc = eventIngestionService.ingestEvent(succDto);
        // Since IP was already quarantined at Stage 1 brute-force, incoming events are tagged blocked_source=true
        assertTrue(savedSucc.isBlockedSource());

        SecurityEventDto sudoDto = new SecurityEventDto();
        sudoDto.setId(UUID.randomUUID());
        sudoDto.setEventType("PRIVILEGE_ELEVATION");
        sudoDto.setSource("LINUX_AUTH_LOG");
        sudoDto.setSeverity("HIGH");
        sudoDto.setSourceIp(null);
        sudoDto.setUsername(user);
        sudoDto.setHostName(host);
        sudoDto.setEventTimestamp(Instant.now());
        eventIngestionService.ingestEvent(sudoDto);

        List<Alert> alerts = alertRepository.findByHostNameIgnoreCaseAndStatusNotIn(host, List.of("RESOLVED", "CLOSED"));
        assertTrue(alerts.stream().anyMatch(a -> "RULE_ACCOUNT_TAKEOVER".equals(a.getRule().getCode())),
                "Expected RULE_ACCOUNT_TAKEOVER alert for host " + host);

        Alert takeoverAlert = alerts.stream().filter(a -> "RULE_ACCOUNT_TAKEOVER".equals(a.getRule().getCode())).findFirst().orElseThrow();
        assertNotNull(takeoverAlert.getIncidentId());
        Incident linkedIncident = incidentRepository.findById(takeoverAlert.getIncidentId()).orElseThrow();
        assertEquals(IncidentPriority.P2, linkedIncident.getPriority(), "Takeover escalation must raise incident priority to P2");
        long remainingMinutes = Duration.between(Instant.now(), linkedIncident.getSlaDueAt()).toMinutes();
        assertTrue(remainingMinutes <= 60 && remainingMinutes >= 45,
                "Escalated P2 incident SLA must tighten to <= 60 minutes (got " + remainingMinutes + "m)");
        List<IncidentPlaybookExecution> executions = executionRepository.findByIncidentId(takeoverAlert.getIncidentId());
        assertFalse(executions.isEmpty(), "Playbook executions must be logged in incident_playbook_executions");
    }

    @Test
    void testVulnerabilityScanAutoTransitionAndRiskWeightValidation() throws Exception {
        String testHost = "vuln-host-" + UUID.randomUUID().toString().substring(0, 6);
        Agent agent = agentService.registerAgent(testHost, "1.1.0");
        UUID assetId = agent.getAsset().getId();

        // Sync unpatched openssh (1:8.9p1-3ubuntu0.4) & sudo (1.8.31-1ubuntu1) -> both POTENTIALLY_VULNERABLE
        agentService.syncPackages(assetId, List.of(
                new PackageReportDto("openssh-server", "openssh", "1:8.9p1-3ubuntu0.4"),
                new PackageReportDto("sudo", "sudo", "1.8.31-1ubuntu1")
        ));

        List<VulnerabilityFinding> findings = findingRepository.findByAssetId(assetId);
        assertTrue(findings.stream().anyMatch(f -> "CVE-2024-6387".equals(f.getCve().getCveId())
                && "POTENTIALLY_VULNERABLE".equals(f.getStatus())));
        assertTrue(findings.stream().anyMatch(f -> "CVE-2021-3156".equals(f.getCve().getCveId())
                && "POTENTIALLY_VULNERABLE".equals(f.getStatus())));

        // Upgrade both packages -> status must automatically transition to PATCHED!
        agentService.syncPackages(assetId, List.of(
                new PackageReportDto("openssh-server", "openssh", "1:8.9p1-3ubuntu0.10"),
                new PackageReportDto("sudo", "sudo", "1.8.31-1ubuntu1.2")
        ));
        List<VulnerabilityFinding> afterPatch = findingRepository.findByAssetId(assetId);
        assertTrue(afterPatch.stream().allMatch(f -> "PATCHED".equals(f.getStatus())),
                "Upgraded packages must transition findings to PATCHED");

        // Risk weights sum validation: invalid sum must return 400
        mockMvc.perform(put("/api/risk/weights")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"asset.weight.criticality\":0.90,\"asset.weight.cve\":0.90}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
}
