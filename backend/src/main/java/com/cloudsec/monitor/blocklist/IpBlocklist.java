package com.cloudsec.monitor.blocklist;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ip_blocklist")
public class IpBlocklist {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @Column(name = "ip_address", nullable = false, unique = true, length = 50)
    private String ipAddress;

    @Column(name = "blocked_by_playbook", nullable = false, length = 100)
    private String blockedByPlaybook;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String reason;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "blocked_at", nullable = false, updatable = false)
    private Instant blockedAt = Instant.now();

    public IpBlocklist() {
    }

    public IpBlocklist(String ipAddress, String blockedByPlaybook, String reason, Instant expiresAt) {
        this.ipAddress = ipAddress;
        this.blockedByPlaybook = blockedByPlaybook;
        this.reason = reason;
        this.expiresAt = expiresAt;
        this.blockedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public void setIpAddress(String ipAddress) {
        this.ipAddress = ipAddress;
    }

    public String getBlockedByPlaybook() {
        return blockedByPlaybook;
    }

    public void setBlockedByPlaybook(String blockedByPlaybook) {
        this.blockedByPlaybook = blockedByPlaybook;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public Instant getBlockedAt() {
        return blockedAt;
    }

    public void setBlockedAt(Instant blockedAt) {
        this.blockedAt = blockedAt;
    }
}
