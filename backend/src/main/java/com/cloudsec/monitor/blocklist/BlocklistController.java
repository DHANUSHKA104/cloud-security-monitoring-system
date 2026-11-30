package com.cloudsec.monitor.blocklist;

import com.cloudsec.monitor.common.exception.ApiException;
import com.cloudsec.monitor.common.exception.ErrorCode;
import com.cloudsec.monitor.security.UserPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/blocklist")
public class BlocklistController {

    private final IpBlocklistService blocklistService;

    public BlocklistController(IpBlocklistService blocklistService) {
        this.blocklistService = blocklistService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST', 'VIEWER')")
    public ResponseEntity<List<IpBlocklist>> getActiveBlocklist() {
        return ResponseEntity.ok(blocklistService.getActiveBlockedIps());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<IpBlocklist> manualBlock(@RequestBody Map<String, String> request) {
        String ip = request.get("ip");
        String reason = request.getOrDefault("reason", "Manual admin quarantine");
        if (ip == null || ip.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "IP address is required");
        }
        IpBlocklist blocked = blocklistService.blockIp(ip, "ADMIN_MANUAL", reason, Duration.ofHours(24));
        if (blocked == null) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Cannot block protected or allowlisted IP address");
        }
        return ResponseEntity.ok(blocked);
    }

    @DeleteMapping("/{ip}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, String>> unblockIp(@PathVariable("ip") String ip) {
        boolean unblocked = blocklistService.unblockIp(ip);
        if (!unblocked) {
            throw new ApiException(ErrorCode.NOT_FOUND, "IP was not found in blocklist");
        }
        return ResponseEntity.ok(Map.of("message", "IP " + ip + " unblocked successfully"));
    }

    @GetMapping("/allowlist")
    @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST', 'VIEWER')")
    public ResponseEntity<List<IpAllowlist>> getAllowlist() {
        return ResponseEntity.ok(blocklistService.getAllowlist());
    }

    @PostMapping("/allowlist")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<IpAllowlist> addAllowlist(
            @RequestBody Map<String, String> request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        String cidr = request.get("cidr");
        String description = request.get("description");
        UUID actorId = principal != null ? principal.getId() : null;
        return ResponseEntity.ok(blocklistService.addAllowlistCidr(cidr, description, actorId));
    }

    @DeleteMapping("/allowlist/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> removeAllowlist(@PathVariable("id") UUID id) {
        blocklistService.removeAllowlistCidr(id);
        return ResponseEntity.noContent().build();
    }
}
