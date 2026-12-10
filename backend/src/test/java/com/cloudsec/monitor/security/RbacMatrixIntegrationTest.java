package com.cloudsec.monitor.security;

import com.cloudsec.monitor.user.Role;
import com.cloudsec.monitor.user.User;
import com.cloudsec.monitor.user.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RbacMatrixIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    private record EndpointCase(
            String method,
            String path,
            String body,
            int noAuthStatus,
            int viewerStatus,
            int analystStatus,
            int adminStatus
    ) {}

    @Test
    @DisplayName("RBAC Matrix enforces expected status across NO_AUTH, VIEWER, ANALYST, ADMIN and prevents IDOR")
    void rbacMatrixAllRolesAndIdor() throws Exception {
        User adminUser = userRepository.save(new User(
                "rbac-admin-" + UUID.randomUUID() + "@cloudsec.local", "hash", "RBAC Admin", Role.ADMIN));
        User analystUser = userRepository.save(new User(
                "rbac-analyst-" + UUID.randomUUID() + "@cloudsec.local", "hash", "RBAC Analyst", Role.ANALYST));
        User viewerUser = userRepository.save(new User(
                "rbac-viewer-" + UUID.randomUUID() + "@cloudsec.local", "hash", "RBAC Viewer", Role.VIEWER));

        UserPrincipal adminPrincipal = UserPrincipal.create(adminUser);
        UserPrincipal analystPrincipal = UserPrincipal.create(analystUser);
        UserPrincipal viewerPrincipal = UserPrincipal.create(viewerUser);

        UUID randomId = UUID.randomUUID();
        List<EndpointCase> cases = List.of(
                new EndpointCase("GET", "/api/dashboard/overview", null, 401, 200, 200, 200),
                new EndpointCase("GET", "/api/events", null, 401, 200, 200, 200),
                new EndpointCase("GET", "/api/alerts", null, 401, 200, 200, 200),
                new EndpointCase("GET", "/api/incidents", null, 401, 200, 200, 200),
                new EndpointCase("GET", "/api/vulnerabilities", null, 401, 200, 200, 200),
                new EndpointCase("GET", "/api/blocklist", null, 401, 200, 200, 200),
                new EndpointCase("GET", "/api/assets", null, 401, 200, 200, 200),
                new EndpointCase("GET", "/api/risk/summary", null, 401, 200, 200, 200),
                new EndpointCase("GET", "/api/risk/weights", null, 401, 200, 200, 200),
                new EndpointCase("GET", "/api/risk/users/" + viewerUser.getId(), null, 401, 403, 200, 200),
                new EndpointCase("GET", "/api/users", null, 401, 403, 403, 200),
                new EndpointCase("GET", "/api/shifts", null, 401, 403, 200, 200),
                new EndpointCase("POST", "/api/monitoring/collect", null, 401, 403, 200, 200),
                new EndpointCase("POST", "/api/alerts/" + randomId + "/resolve", null, 401, 403, 404, 404),
                new EndpointCase("POST", "/api/incidents/" + randomId + "/acknowledge", null, 401, 403, 404, 404),
                new EndpointCase("GET", "/api/reports/incident/" + randomId + "/pdf", null, 401, 403, 404, 404),
                new EndpointCase("GET", "/api/reports/incident/" + randomId + "/csv", null, 401, 403, 404, 404),
                new EndpointCase("PUT", "/api/sla-policies/P1", "{\"resolveMinutes\":15,\"firstEscalationPct\":25,\"secondEscalationPct\":75}", 401, 403, 403, 200),
                new EndpointCase("POST", "/api/blocklist", "{\"ip\":\"203.0.113.200\",\"reason\":\"Test\"}", 401, 403, 403, 200),
                // IDOR checks on /api/users/{otherId}: only ADMIN or self allowed
                new EndpointCase("GET", "/api/users/" + adminUser.getId(), null, 401, 403, 403, 200),
                new EndpointCase("GET", "/api/users/" + viewerUser.getId(), null, 401, 200, 403, 200),
                new EndpointCase("GET", "/api/users/" + analystUser.getId(), null, 401, 403, 200, 200)
        );

        for (EndpointCase c : cases) {
            perform(c, null).andExpect(status().is(c.noAuthStatus()));
            perform(c, viewerPrincipal).andExpect(status().is(c.viewerStatus()));
            perform(c, analystPrincipal).andExpect(status().is(c.analystStatus()));
            perform(c, adminPrincipal).andExpect(status().is(c.adminStatus()));
        }
    }

    private org.springframework.test.web.servlet.ResultActions perform(EndpointCase c, UserPrincipal principal) throws Exception {
        MockHttpServletRequestBuilder req = switch (c.method()) {
            case "POST" -> post(c.path());
            case "PUT" -> put(c.path());
            case "DELETE" -> delete(c.path());
            default -> get(c.path());
        };
        req.contentType(MediaType.APPLICATION_JSON);
        if (c.body() != null) {
            req.content(c.body());
        }
        if (principal != null) {
            req.with(SecurityMockMvcRequestPostProcessors.user(principal));
        }
        return mockMvc.perform(req);
    }
}
