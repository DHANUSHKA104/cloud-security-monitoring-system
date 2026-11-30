package com.cloudsec.monitor.agent;

import com.cloudsec.monitor.agent.dto.PackageReportDto;
import com.cloudsec.monitor.event.EventIngestionService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api")
public class AgentController {

    private final AgentService agentService;
    private final AgentRepository agentRepository;
    private final EventIngestionService ingestionService;

    public AgentController(
            AgentService agentService,
            AgentRepository agentRepository,
            EventIngestionService ingestionService
    ) {
        this.agentService = agentService;
        this.agentRepository = agentRepository;
        this.ingestionService = ingestionService;
    }

    private void authenticateAgent(String agentKey) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
            return;
        }
        ingestionService.validateAgentKey(agentKey);
    }

    @PostMapping("/agents/register")
    public ResponseEntity<Agent> register(
            @RequestHeader(value = "X-Agent-Key", required = false) String agentKey,
            @RequestBody Map<String, String> body
    ) {
        authenticateAgent(agentKey);
        String hostname = body.get("hostname");
        String version = body.getOrDefault("version", "1.0.0");
        Agent agent = agentService.registerAgent(hostname, version);
        return ResponseEntity.ok(agent);
    }

    @PostMapping("/agents/heartbeat")
    public ResponseEntity<Map<String, String>> heartbeat(
            @RequestHeader(value = "X-Agent-Key", required = false) String agentKey,
            @RequestBody Map<String, String> body
    ) {
        authenticateAgent(agentKey);
        String hostname = body.get("hostname");
        agentService.heartbeat(hostname);
        return ResponseEntity.ok(Map.of("status", "HEARTBEAT_ACK"));
    }

    @PostMapping("/assets/{id}/packages")
    public ResponseEntity<Map<String, Object>> syncPackages(
            @RequestHeader(value = "X-Agent-Key", required = false) String agentKey,
            @PathVariable("id") UUID assetId,
            @RequestBody List<PackageReportDto> packages
    ) {
        authenticateAgent(agentKey);
        Map<String, Object> result = agentService.syncPackages(assetId, packages);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/agents")
    @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST', 'VIEWER')")
    public ResponseEntity<List<Agent>> listAgents() {
        return ResponseEntity.ok(agentRepository.findAll());
    }
}
