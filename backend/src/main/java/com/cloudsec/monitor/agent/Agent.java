package com.cloudsec.monitor.agent;

import com.cloudsec.monitor.asset.Asset;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "agents")
public class Agent {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "asset_id")
    private Asset asset;

    @Column(nullable = false, unique = true, length = 100)
    private String hostname;

    @Column(name = "agent_version", nullable = false, length = 30)
    private String agentVersion;

    @Column(name = "last_seen_at")
    private Instant lastSeenAt = Instant.now();

    public Agent() {
    }

    public Agent(Asset asset, String hostname, String agentVersion) {
        this.asset = asset;
        this.hostname = hostname;
        this.agentVersion = agentVersion;
        this.lastSeenAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public Asset getAsset() {
        return asset;
    }

    public void setAsset(Asset asset) {
        this.asset = asset;
    }

    public String getHostname() {
        return hostname;
    }

    public void setHostname(String hostname) {
        this.hostname = hostname;
    }

    public String getAgentVersion() {
        return agentVersion;
    }

    public void setAgentVersion(String agentVersion) {
        this.agentVersion = agentVersion;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public void setLastSeenAt(Instant lastSeenAt) {
        this.lastSeenAt = lastSeenAt;
    }

    @Transient
    public String getConnectionStatus() {
        if (lastSeenAt == null) return "OFFLINE";
        long ageSeconds = java.time.Duration.between(lastSeenAt, Instant.now()).getSeconds();
        if (ageSeconds <= 30) return "ONLINE";
        if (ageSeconds <= 120) return "DEGRADED";
        return "OFFLINE";
    }
}
