package com.cloudsec.monitor.api;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.lessThan;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ApiRobustnessIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Invalid, oversized, and malformed inputs return structured 4xx instead of 500")
    @WithMockUser(username = "admin@cloudsec.local", roles = {"ADMIN"})
    void malformedAndInvalidInputsReturn4xx() throws Exception {
        // Malformed JSON
        mockMvc.perform(post("/api/incidents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().is(allOf(greaterThanOrEqualTo(400), lessThan(500))))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // Invalid path UUID
        mockMvc.perform(get("/api/incidents/not-a-uuid"))
                .andExpect(status().is(allOf(greaterThanOrEqualTo(400), lessThan(500))))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // Invalid enum filter
        mockMvc.perform(get("/api/incidents").param("priority", "INVALID_PRIORITY"))
                .andExpect(status().is(allOf(greaterThanOrEqualTo(400), lessThan(500))))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // Negative page on /api/incidents and /api/users -> 400
        mockMvc.perform(get("/api/incidents").param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/users").param("page", "-5"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // Oversized size clamped safely to <= 100
        mockMvc.perform(get("/api/incidents").param("size", "99999"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/events").param("size", "99999"))
                .andExpect(status().isOk());

        // Oversized title/fields on POST /api/incidents -> 4xx validation error
        String tooLongTitle = "X".repeat(600);
        mockMvc.perform(post("/api/incidents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + tooLongTitle + "\",\"description\":\"desc\",\"priority\":\"P2\",\"category\":\"AUTH_ATTACK\"}"))
                .andExpect(status().is(allOf(greaterThanOrEqualTo(400), lessThan(500))));

        // Invalid weight sum on PUT /api/risk/weights -> 400
        mockMvc.perform(put("/api/risk/weights")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"asset.weight.criticality\": 0.99}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    @DisplayName("Optional null/typed filters across native and JPQL search queries never trigger 42P18 or 500")
    @WithMockUser(username = "admin@cloudsec.local", roles = {"ADMIN"})
    void nullFilterCombinationsDoNotThrow42p18() throws Exception {
        mockMvc.perform(get("/api/events")).andExpect(status().isOk());
        mockMvc.perform(get("/api/events").param("eventType", "AUTH_LOGIN_FAILED").param("severity", "MEDIUM")).andExpect(status().isOk());
        mockMvc.perform(get("/api/events").param("q", "ssh").param("hostName", "prod")).andExpect(status().isOk());

        mockMvc.perform(get("/api/incidents")).andExpect(status().isOk());
        mockMvc.perform(get("/api/incidents").param("status", "OPEN").param("priority", "P1").param("slaState", "BREACHED")).andExpect(status().isOk());

        mockMvc.perform(get("/api/alerts")).andExpect(status().isOk());
        mockMvc.perform(get("/api/alerts").param("severity", "HIGH").param("status", "NEW")).andExpect(status().isOk());

        mockMvc.perform(get("/api/assets")).andExpect(status().isOk());
        mockMvc.perform(get("/api/assets").param("search", "ubuntu").param("criticality", "CRITICAL")).andExpect(status().isOk());

        mockMvc.perform(get("/api/vulnerabilities")).andExpect(status().isOk());
        mockMvc.perform(get("/api/vulnerabilities").param("severity", "CRITICAL").param("status", "OPEN")).andExpect(status().isOk());
    }
}
