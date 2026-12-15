package com.cloudsec.monitor.dashboard;

import com.cloudsec.monitor.user.Role;
import com.cloudsec.monitor.user.User;
import com.cloudsec.monitor.user.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DashboardConsistencyIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EntityManager entityManager;

    private void clearRuntimeTables() {
        jdbcTemplate.execute("""
                DELETE FROM alert_evidence;
                DELETE FROM alerts;
                DELETE FROM sequence_tracking_instances;
                DELETE FROM ip_blocklist;
                DELETE FROM vulnerability_findings;
                DELETE FROM asset_packages;
                DELETE FROM risk_score_history;
                DELETE FROM security_events;
                DELETE FROM system_metrics;
                DELETE FROM incident_playbook_executions;
                DELETE FROM incident_events;
                DELETE FROM incidents;
                DELETE FROM agents;
                DELETE FROM assets;
                DELETE FROM refresh_tokens;
                DELETE FROM shifts;
                DELETE FROM user_skills;
                DELETE FROM team_members;
                UPDATE ip_allowlist SET created_by = NULL;
                """);
    }

    @Test
    @DisplayName("State matrix: empty runtime DB returns null SLA/MTTR/MTTA and unassigned incident timeline note with zero analysts")
    @WithMockUser(username = "admin@cloudsec.local", roles = {"ADMIN"})
    void emptyStateAndZeroAnalystsMatrix() throws Exception {
        clearRuntimeTables();
        jdbcTemplate.update("DELETE FROM users WHERE LOWER(email) <> 'admin@cloudsec.local'");
        if (userRepository.findByEmailIgnoreCase("admin@cloudsec.local").isEmpty()) {
            userRepository.saveAndFlush(new User("admin@cloudsec.local", "hash", "Admin", Role.ADMIN));
        }
        entityManager.flush();

        String overviewJson = mockMvc.perform(get("/api/dashboard/overview"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode root = objectMapper.readTree(overviewJson);
        assertValueHygiene(root);

        JsonNode summary = root.get("summary");
        assertEquals(0, summary.get("openIncidents").asInt());
        assertTrue(summary.get("slaCompliancePct").isNull(), "Empty DB must return null slaCompliancePct, not 100%");
        assertTrue(summary.get("mttrMinutes").isNull());
        assertTrue(summary.get("mttaMinutes").isNull());
        assertEquals(0, summary.get("atRiskCount").asInt());
        assertEquals(0, summary.get("breachedCount").asInt());

        // Zero analysts: creating an incident leaves assignee null and records AUTO_ASSIGN_SKIPPED
        String createdJson = mockMvc.perform(post("/api/incidents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Zero Analyst Test\",\"description\":\"Check unassigned fallback\",\"priority\":\"P2\",\"category\":\"AUTH_ATTACK\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        JsonNode createdRoot = objectMapper.readTree(createdJson);
        JsonNode incNode = createdRoot.has("incident") ? createdRoot.get("incident") : createdRoot;
        assertTrue(incNode.get("assignee").isNull(), "Expected unassigned incident when zero analysts exist");

        UUID incidentId = UUID.fromString(incNode.get("id").asText());
        entityManager.flush();
        Integer skippedNotes = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM incident_events WHERE incident_id = ? AND type = 'AUTO_ASSIGN_SKIPPED'",
                Integer.class, incidentId);
        assertEquals(1, skippedNotes);
    }

    @Test
    @DisplayName("Dashboard overview matches independent SQL counts, Risk Index, Vulnerabilities, Blocklist, and Value Hygiene")
    @WithMockUser(username = "admin@cloudsec.local", roles = {"ADMIN"})
    void independentSqlConsistencyAndCrossPageParity() throws Exception {
        clearRuntimeTables();

        User admin = userRepository.findByEmailIgnoreCase("admin@cloudsec.local")
                .orElseGet(() -> userRepository.saveAndFlush(new User("admin@cloudsec.local", "hash", "SOC Admin", Role.ADMIN)));
        entityManager.flush();

        UUID assetId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO assets (id, code, name, type, cloud_provider, criticality, status, active) VALUES (?, ?, ?, 'VIRTUAL_MACHINE', 'AWS', 'CRITICAL', 'ACTIVE', true)",
                assetId, "AST-VERIFY-01", "ubuntu-verify-01");

        // CVE finding on asset
        jdbcTemplate.update(
                "INSERT INTO vulnerability_findings (id, asset_id, cve_id, cve_product, installed_version, fixed_version, cvss_score, severity, status) VALUES (?, ?, 'CVE-2024-6387', 'openssh', '1:8.9p1-3ubuntu0.4', '1:8.9p1-3ubuntu0.10', 8.1, 'HIGH', 'POTENTIALLY_VULNERABLE')",
                UUID.randomUUID(), assetId);

        // Blocklist entry (future expiry)
        Instant now = Instant.now();
        jdbcTemplate.update(
                "INSERT INTO ip_blocklist (id, ip_address, blocked_by_playbook, reason, expires_at, blocked_at) VALUES (?, '203.0.113.99', 'PB-AUTH-01', 'Verify block', ?, ?)",
                UUID.randomUUID(), Timestamp.from(now.plus(Duration.ofHours(24))), Timestamp.from(now));

        // 4 Incidents across SLA states:
        // 1) Open within SLA (ack 10m human)
        UUID i1 = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO incidents (id, code, title, priority, status, category, created_by, created_at, acknowledged_at, sla_due_at) VALUES (?, 'INC-2026-9901', 'Open Track', 'P2', 'IN_PROGRESS', 'AUTH_ATTACK', ?, ?, ?, ?)",
                i1, admin.getId(), Timestamp.from(now.minus(Duration.ofMinutes(15))), Timestamp.from(now.minus(Duration.ofMinutes(5))), Timestamp.from(now.plus(Duration.ofMinutes(45))));

        // 2) Open AT RISK (no human ack, <=50% remaining of 60m)
        UUID i2 = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO incidents (id, code, title, priority, status, category, created_by, created_at, sla_due_at) VALUES (?, 'INC-2026-9902', 'At Risk Inc', 'P2', 'OPEN', 'AUTH_ATTACK', ?, ?, ?)",
                i2, admin.getId(), Timestamp.from(now.minus(Duration.ofMinutes(40))), Timestamp.from(now.plus(Duration.ofMinutes(20))));

        // 3) Open BREACHED
        UUID i3 = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO incidents (id, code, title, priority, status, category, created_by, created_at, sla_due_at) VALUES (?, 'INC-2026-9903', 'Breached Inc', 'P3', 'OPEN', 'MALWARE', ?, ?, ?)",
                i3, admin.getId(), Timestamp.from(now.minus(Duration.ofMinutes(300))), Timestamp.from(now.minus(Duration.ofMinutes(60))));

        // 4) Resolved within SLA (30m resolve, 5m ack)
        UUID i4 = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO incidents (id, code, title, priority, status, category, created_by, created_at, acknowledged_at, resolved_at, sla_due_at) VALUES (?, 'INC-2026-9904', 'Resolved Inc', 'P4', 'RESOLVED', 'POLICY_VIOLATION', ?, ?, ?, ?, ?)",
                i4, admin.getId(), Timestamp.from(now.minus(Duration.ofMinutes(50))), Timestamp.from(now.minus(Duration.ofMinutes(45))), Timestamp.from(now.minus(Duration.ofMinutes(20))), Timestamp.from(now.plus(Duration.ofMinutes(100))));

        // Risk history snapshots in distinct UTC 5-min buckets
        jdbcTemplate.update("INSERT INTO risk_score_history (entity_type, entity_id, score, recorded_at) VALUES ('ORG', 'GLOBAL', 42, ?)",
                Timestamp.from(now.minus(Duration.ofMinutes(12))));
        jdbcTemplate.update("INSERT INTO risk_score_history (entity_type, entity_id, score, recorded_at) VALUES ('ORG', 'GLOBAL', 45, ?)",
                Timestamp.from(now.minus(Duration.ofMinutes(2))));

        // Fetch dashboard & cross-page endpoints
        JsonNode overview = objectMapper.readTree(mockMvc.perform(get("/api/dashboard/overview"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        JsonNode riskSummary = objectMapper.readTree(mockMvc.perform(get("/api/risk/summary"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        JsonNode vulnsPage = objectMapper.readTree(mockMvc.perform(get("/api/vulnerabilities"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        JsonNode blocklist = objectMapper.readTree(mockMvc.perform(get("/api/blocklist"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());

        assertValueHygiene(overview);
        assertValueHygiene(riskSummary);
        JsonNode topRiskUsers = riskSummary.get("topRiskUsers");
        if (topRiskUsers != null && topRiskUsers.isArray()) {
            for (JsonNode topUser : topRiskUsers) {
                assertTrue(topUser.hasNonNull("email") && !topUser.get("email").asText().isBlank(),
                        "Top risk users must include unique email identifier");
            }
        }

        // Independent SQL cross-checks
        Integer sqlOpen = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM incidents WHERE status NOT IN ('RESOLVED', 'CLOSED')", Integer.class);
        Integer sqlBreached = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM incidents WHERE status NOT IN ('RESOLVED', 'CLOSED') AND sla_due_at < CURRENT_TIMESTAMP", Integer.class);
        Integer sqlTotal = jdbcTemplate.queryForObject("SELECT count(*) FROM incidents", Integer.class);

        JsonNode summary = overview.get("summary");
        assertEquals(sqlOpen, summary.get("openIncidents").asInt());
        assertEquals(sqlBreached, summary.get("breachedCount").asInt());
        assertEquals(1, summary.get("atRiskCount").asInt());
        // 3 of 4 in SLA = 75.0%
        assertEquals(75.0, summary.get("slaCompliancePct").asDouble(), 0.2);
        // Human MTTA: (10 + 5)/2 = 7.5m; MTTR: 30.0m
        assertEquals(7.5, summary.get("mttaMinutes").asDouble(), 0.2);
        assertEquals(30.0, summary.get("mttrMinutes").asDouble(), 0.2);

        // Unified Threat Score == Org Risk Summary Index
        assertEquals(riskSummary.get("threatIndex").asInt(), Math.round(summary.get("threatScore").asDouble()));
        assertEquals(riskSummary.get("threatLevel").asText(), summary.get("threatLevel").asText());

        // Queue matches breached + atRisk
        assertEquals(summary.get("breachedCount").asInt() + summary.get("atRiskCount").asInt(), overview.get("atRisk").size());

        // Incidents-by-status donut sum == SQL total
        int statusSum = 0;
        Iterator<Map.Entry<String, JsonNode>> fields = overview.get("incidentsByStatus").fields();
        while (fields.hasNext()) {
            statusSum += fields.next().getValue().asInt();
        }
        assertEquals(sqlTotal, statusSum);

        // Vulnerabilities donut sum == /api/vulnerabilities totalElements
        int vulnSum = 0;
        Iterator<Map.Entry<String, JsonNode>> vFields = overview.get("vulnsBySeverity").fields();
        while (vFields.hasNext()) {
            vulnSum += vFields.next().getValue().asInt();
        }
        assertEquals(vulnsPage.get("totalElements").asInt(), vulnSum);

        // Blocklist count matches SQL active
        assertEquals(1, blocklist.size());

        // Risk trend points have explicit UTC suffix and unique x-axis labels
        Set<String> seenBuckets = new HashSet<>();
        for (JsonNode pt : overview.get("riskTrend")) {
            String t = pt.get("time").asText();
            assertTrue(t.endsWith("UTC"), "Expected UTC suffix on riskTrend timestamp: " + t);
            assertTrue(seenBuckets.add(t), "Duplicate bucket timestamp in riskTrend: " + t);
        }
    }

    private void assertValueHygiene(JsonNode node) {
        if (node == null) return;
        if (node.isTextual()) {
            String val = node.asText();
            assertFalse("NaN".equalsIgnoreCase(val) || "undefined".equalsIgnoreCase(val)
                    || "Infinity".equalsIgnoreCase(val) || val.contains("[object Object]"),
                    "Disallowed value found in API payload: " + val);
        } else if (node.isNumber()) {
            double d = node.asDouble();
            assertFalse(Double.isNaN(d) || Double.isInfinite(d), "Non-finite number in API payload");
        } else if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> it = node.fields();
            while (it.hasNext()) {
                Map.Entry<String, JsonNode> e = it.next();
                if (("slaCompliancePct".equals(e.getKey()) || "threatScore".equals(e.getKey()) || "threatIndex".equals(e.getKey()))
                        && !e.getValue().isNull()) {
                    double pct = e.getValue().asDouble();
                    assertTrue(pct >= 0.0 && pct <= 100.0, e.getKey() + " out of [0,100]: " + pct);
                }
                assertValueHygiene(e.getValue());
            }
        } else if (node.isArray()) {
            for (JsonNode item : node) {
                assertValueHygiene(item);
            }
        }
    }
}
