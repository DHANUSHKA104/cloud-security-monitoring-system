package com.cloudsec.monitor.event;

import com.cloudsec.monitor.common.dto.PageResponse;
import com.cloudsec.monitor.common.exception.ApiException;
import com.cloudsec.monitor.common.exception.ErrorCode;
import com.cloudsec.monitor.event.dto.SecurityEventDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/events")
public class EventController {

    private final EventIngestionService ingestionService;
    private final SecurityEventRepository eventRepository;

    public EventController(EventIngestionService ingestionService, SecurityEventRepository eventRepository) {
        this.ingestionService = ingestionService;
        this.eventRepository = eventRepository;
    }

    private void authenticateIngestion(String agentKey) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
            return; // Authenticated via JWT
        }
        ingestionService.validateAgentKey(agentKey);
    }

    @PostMapping
    public ResponseEntity<SecurityEventDto> ingestSingle(
            @RequestHeader(value = "X-Agent-Key", required = false) String agentKey,
            @RequestBody SecurityEventDto dto
    ) {
        authenticateIngestion(agentKey);
        SecurityEvent saved = ingestionService.ingestEvent(dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(SecurityEventDto.fromEntity(saved));
    }

    @PostMapping("/bulk")
    public ResponseEntity<Map<String, Object>> ingestBulk(
            @RequestHeader(value = "X-Agent-Key", required = false) String agentKey,
            @RequestBody List<SecurityEventDto> batch
    ) {
        authenticateIngestion(agentKey);
        List<SecurityEvent> saved = ingestionService.ingestBatch(batch);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "ingestedCount", saved.size(),
                "status", "SUCCESS"
        ));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST', 'VIEWER')")
    public ResponseEntity<PageResponse<SecurityEventDto>> searchEvents(
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String sourceIp,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String hostName,
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Instant startTime,
            @RequestParam(required = false) Instant endTime,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        int pageSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(Math.max(page, 0), pageSize);

        String trimmedQ = (q != null && !q.isBlank()) ? q.trim() : null;
        String qPattern = trimmedQ != null ? "%" + trimmedQ + "%" : null;

        Page<SecurityEvent> eventPage = eventRepository.searchEventsSafe(
                (eventType != null && !eventType.isBlank()) ? eventType : null,
                (sourceIp != null && !sourceIp.isBlank()) ? sourceIp : null,
                (username != null && !username.isBlank()) ? username : null,
                (hostName != null && !hostName.isBlank()) ? hostName : null,
                (severity != null && !severity.isBlank()) ? severity : null,
                startTime,
                endTime,
                trimmedQ,
                qPattern,
                pageable
        );

        List<SecurityEventDto> dtoList = eventPage.getContent().stream()
                .map(SecurityEventDto::fromEntity)
                .collect(Collectors.toList());

        return ResponseEntity.ok(PageResponse.of(eventPage, dtoList));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST', 'VIEWER')")
    public ResponseEntity<SecurityEventDto> getEventById(@PathVariable("id") UUID id) {
        SecurityEvent event = eventRepository.findById(id)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Security event not found with ID: " + id));
        return ResponseEntity.ok(SecurityEventDto.fromEntity(event));
    }

    @GetMapping("/stats")
    @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST', 'VIEWER')")
    public ResponseEntity<Map<String, Object>> getEventStats() {
        Instant past24Hours = Instant.now().minusSeconds(86400);
        long total24h = eventRepository.countByEventTimestampAfter(past24Hours);
        long failedLogins24h = eventRepository.countByEventTypeAndEventTimestampAfter("AUTH_LOGIN_FAILED", past24Hours);
        List<Object[]> distribution = eventRepository.countByEventTypeGroup(past24Hours);

        Map<String, Long> distMap = new HashMap<>();
        for (Object[] row : distribution) {
            distMap.put((String) row[0], ((Number) row[1]).longValue());
        }

        // Compute hourly normal vs anomalous/blocked buckets using event_timestamp
        List<SecurityEvent> recentEvents = eventRepository.findByEventTimestampAfterOrderByEventTimestampAsc(past24Hours);
        DateTimeFormatter hourFmt = DateTimeFormatter.ofPattern("HH:00").withZone(ZoneOffset.UTC);
        Instant nowHour = Instant.now().truncatedTo(ChronoUnit.HOURS);

        Map<String, long[]> buckets = new LinkedHashMap<>();
        for (int i = 23; i >= 0; i--) {
            Instant slot = nowHour.minus(i, ChronoUnit.HOURS);
            buckets.put(hourFmt.format(slot), new long[]{0L, 0L}); // [normal, anomalyOrBlocked]
        }

        for (SecurityEvent ev : recentEvents) {
            String key = hourFmt.format(ev.getEventTimestamp().truncatedTo(ChronoUnit.HOURS));
            long[] counts = buckets.get(key);
            if (counts != null) {
                boolean isAnom = ev.isBlockedSource()
                        || "HIGH".equalsIgnoreCase(ev.getSeverity())
                        || "CRITICAL".equalsIgnoreCase(ev.getSeverity())
                        || "AUTH_LOGIN_FAILED".equalsIgnoreCase(ev.getEventType())
                        || "PRIVILEGE_ELEVATION".equalsIgnoreCase(ev.getEventType());
                if (isAnom) {
                    counts[1]++;
                } else {
                    counts[0]++;
                }
            }
        }

        List<Map<String, Object>> hourlySeries = new ArrayList<>();
        for (Map.Entry<String, long[]> entry : buckets.entrySet()) {
            hourlySeries.add(Map.of(
                    "hour", entry.getKey(),
                    "normal", entry.getValue()[0],
                    "anomalous", entry.getValue()[1]
            ));
        }

        return ResponseEntity.ok(Map.of(
                "totalEvents24h", total24h,
                "failedLogins24h", failedLogins24h,
                "distribution", distMap,
                "hourlyVolume", hourlySeries
        ));
    }
}
