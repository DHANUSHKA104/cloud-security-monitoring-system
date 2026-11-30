package com.cloudsec.monitor.event;

import com.cloudsec.monitor.blocklist.IpBlocklistService;
import com.cloudsec.monitor.common.exception.ApiException;
import com.cloudsec.monitor.common.exception.ErrorCode;
import com.cloudsec.monitor.detection.DetectionEngine;
import com.cloudsec.monitor.event.dto.SecurityEventDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

@Service
public class EventIngestionService {

    private static final Logger log = LoggerFactory.getLogger(EventIngestionService.class);

    public static final int MAX_BATCH_SIZE = 500;
    public static final int MAX_PAYLOAD_BYTES = 16384;

    public static final Set<String> ALLOWED_EVENT_TYPES = Set.of(
            "AUTH_LOGIN_FAILED",
            "AUTH_LOGIN_SUCCESS",
            "AUTH_ACCOUNT_LOCKED",
            "PRIVILEGE_ELEVATION",
            "SECURITY_BLOCKED_REQUEST",
            "PROCESS_EXEC",
            "FILE_ACCESS",
            "NETWORK_CONN"
    );

    private final SecurityEventRepository eventRepository;
    private final DetectionEngine detectionEngine;
    private final IpBlocklistService ipBlocklistService;
    private final JdbcTemplate jdbcTemplate;
    private final String expectedAgentKey;

    public EventIngestionService(
            SecurityEventRepository eventRepository,
            DetectionEngine detectionEngine,
            IpBlocklistService ipBlocklistService,
            JdbcTemplate jdbcTemplate,
            @Value("${app.agent.api-key}") String expectedAgentKey
    ) {
        this.eventRepository = eventRepository;
        this.detectionEngine = detectionEngine;
        this.ipBlocklistService = ipBlocklistService;
        this.jdbcTemplate = jdbcTemplate;
        this.expectedAgentKey = expectedAgentKey;
    }

    public void validateAgentKey(String providedKey) {
        if (expectedAgentKey == null || expectedAgentKey.isBlank()) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "Server AGENT_API_KEY is not configured");
        }
        if (providedKey == null || providedKey.isBlank()) {
            throw new ApiException(ErrorCode.UNAUTHENTICATED, "Missing X-Agent-Key header");
        }
        byte[] a = providedKey.getBytes(StandardCharsets.UTF_8);
        byte[] b = expectedAgentKey.getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(a, b)) {
            throw new ApiException(ErrorCode.UNAUTHENTICATED, "Invalid X-Agent-Key");
        }
    }

    public SecurityEvent ingestEvent(SecurityEventDto dto) {
        if (dto.getHostName() == null || dto.getHostName().isBlank()) {
            dto.setHostName("unknown-host");
        }
        if (dto.getEventType() == null || dto.getEventType().isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "eventType is required");
        }
        String normalizedType = dto.getEventType().trim().toUpperCase();
        if (!ALLOWED_EVENT_TYPES.contains(normalizedType)) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR,
                    "Unsupported eventType '" + dto.getEventType() + "'. Allowed: " + ALLOWED_EVENT_TYPES);
        }
        if (dto.getSeverity() == null || dto.getSeverity().isBlank()) {
            dto.setSeverity("INFO");
        }
        if (dto.getSource() == null || dto.getSource().isBlank()) {
            dto.setSource("AGENT");
        }
        if (dto.getEventTimestamp() == null) {
            dto.setEventTimestamp(Instant.now());
        }

        String rawPayload = dto.getRawPayload() != null ? dto.getRawPayload() : "{}";
        if (rawPayload.getBytes(StandardCharsets.UTF_8).length > MAX_PAYLOAD_BYTES) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR,
                    "rawPayload exceeds maximum size limit of " + MAX_PAYLOAD_BYTES + " bytes");
        }

        UUID eventId = dto.getId();
        if (eventId == null) {
            String seed = dto.getHostName() + ":" + normalizedType + ":" + dto.getEventTimestamp() + ":" + dto.getUsername();
            eventId = UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8));
        }

        String normalizedIp = IpBlocklistService.normalizeIp(dto.getSourceIp());
        String correlationKey = dto.getCorrelationKey();
        if (correlationKey == null || correlationKey.isBlank()) {
            String user = (dto.getUsername() != null && !dto.getUsername().isBlank()) ? dto.getUsername().trim() : "unknown";
            correlationKey = user + "@" + dto.getHostName().trim();
        }

        boolean isBlocked = normalizedIp != null && !normalizedIp.isBlank() && ipBlocklistService.isBlocked(normalizedIp);

        // True PostgreSQL ON CONFLICT (id) DO NOTHING RETURNING id idempotency
        List<UUID> insertedIds = jdbcTemplate.query(
                "INSERT INTO security_events (id, event_type, source, severity, source_ip, dest_ip, username, host_name, correlation_key, blocked_source, event_timestamp, raw_payload) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb)) " +
                        "ON CONFLICT (id) DO NOTHING RETURNING id",
                (rs, rowNum) -> UUID.fromString(rs.getString("id")),
                eventId,
                normalizedType,
                dto.getSource().trim(),
                dto.getSeverity().trim().toUpperCase(),
                normalizedIp,
                IpBlocklistService.normalizeIp(dto.getDestIp()),
                dto.getUsername(),
                dto.getHostName().trim(),
                correlationKey,
                isBlocked,
                Timestamp.from(dto.getEventTimestamp()),
                rawPayload
        );

        SecurityEvent saved = eventRepository.findById(eventId)
                .orElseThrow(() -> new ApiException(ErrorCode.INTERNAL_ERROR, "Failed to read ingested event"));

        // Run detection ONLY for newly inserted rows (RETURNING non-empty), fault-tolerantly
        if (!insertedIds.isEmpty()) {
            try {
                detectionEngine.processEvent(saved);
            } catch (Exception e) {
                log.error("Detection evaluation error for event {} (ingestion preserved): {}", eventId, e.getMessage());
            }
        }

        return saved;
    }

    public List<SecurityEvent> ingestBatch(List<SecurityEventDto> batch) {
        if (batch == null || batch.isEmpty()) {
            return List.of();
        }
        if (batch.size() > MAX_BATCH_SIZE) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Batch size exceeds maximum limit of " + MAX_BATCH_SIZE + " events");
        }

        List<SecurityEvent> ingested = new ArrayList<>();
        for (SecurityEventDto dto : batch) {
            try {
                ingested.add(ingestEvent(dto));
            } catch (ApiException ae) {
                throw ae;
            } catch (Exception e) {
                log.warn("Error ingesting batch item {}: {}", dto.getEventType(), e.getMessage());
            }
        }
        return ingested;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public SecurityEvent recordInternalEvent(
            String eventType,
            String severity,
            String sourceIp,
            String username,
            String hostName,
            String rawPayload
    ) {
        SecurityEventDto dto = new SecurityEventDto();
        dto.setId(UUID.randomUUID());
        dto.setEventType(eventType);
        dto.setSource("INTERNAL_AUTH");
        dto.setSeverity(severity != null ? severity : "INFO");
        dto.setSourceIp(IpBlocklistService.normalizeIp(sourceIp));
        dto.setUsername(username);
        dto.setHostName(hostName != null ? hostName : "cloudsec-auth");
        dto.setEventTimestamp(Instant.now());
        dto.setRawPayload(rawPayload != null ? rawPayload : "{}");
        return ingestEvent(dto);
    }
}
