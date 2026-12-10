package com.cloudsec.monitor.dashboard;

import com.cloudsec.monitor.asset.Asset;
import com.cloudsec.monitor.asset.AssetRepository;
import com.cloudsec.monitor.asset.CloudProvider;
import com.cloudsec.monitor.asset.Criticality;
import com.cloudsec.monitor.detection.AlertRepository;
import com.cloudsec.monitor.event.SecurityEvent;
import com.cloudsec.monitor.event.SecurityEventRepository;
import com.cloudsec.monitor.playbook.PlaybookRepository;
import com.cloudsec.monitor.playbook.IncidentPlaybookExecutionRepository;
import com.cloudsec.monitor.risk.RiskScoreHistoryRepository;
import com.cloudsec.monitor.risk.RiskScoringService;
import com.cloudsec.monitor.vulnerability.VulnerabilityFindingRepository;
import com.cloudsec.monitor.vulnerability.VulnerabilityScannerService;
import com.cloudsec.monitor.dashboard.dto.AnalystWorkloadResponse;
import com.cloudsec.monitor.dashboard.dto.DashboardEventFeedResponse;
import com.cloudsec.monitor.dashboard.dto.DashboardInsightsResponse;
import com.cloudsec.monitor.dashboard.dto.DashboardSummaryResponse;
import com.cloudsec.monitor.dashboard.dto.DashboardTrendsResponse;
import com.cloudsec.monitor.incident.Incident;
import com.cloudsec.monitor.incident.IncidentEvent;
import com.cloudsec.monitor.incident.IncidentEventRepository;
import com.cloudsec.monitor.incident.IncidentPriority;
import com.cloudsec.monitor.incident.IncidentRepository;
import com.cloudsec.monitor.incident.IncidentStatus;
import com.cloudsec.monitor.incident.SlaState;
import com.cloudsec.monitor.incident.dto.IncidentResponse;
import com.cloudsec.monitor.risk.RiskScoreHistory;
import com.cloudsec.monitor.shift.Shift;
import com.cloudsec.monitor.shift.ShiftRepository;
import com.cloudsec.monitor.user.Role;
import com.cloudsec.monitor.user.User;
import com.cloudsec.monitor.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class DashboardService {

    private static final Logger log = LoggerFactory.getLogger(DashboardService.class);
    private static final List<IncidentStatus> CLOSED_STATUSES = List.of(IncidentStatus.RESOLVED, IncidentStatus.CLOSED);

    private final IncidentRepository incidentRepository;
    private final IncidentEventRepository incidentEventRepository;
    private final UserRepository userRepository;
    private final ShiftRepository shiftRepository;
    private final RestClient restClient;

    @Autowired(required = false)
    private AssetRepository assetRepository;

    @Autowired(required = false)
    private PlaybookRepository playbookRepository;

    @Autowired(required = false)
    private IncidentPlaybookExecutionRepository executionRepository;

    @Autowired(required = false)
    private AlertRepository alertRepository;

    @Autowired(required = false)
    private VulnerabilityFindingRepository findingRepository;

    @Autowired(required = false)
    private SecurityEventRepository securityEventRepository;

    @Autowired(required = false)
    private RiskScoringService riskScoringService;

    @Autowired(required = false)
    private RiskScoreHistoryRepository riskScoreHistoryRepository;

    public DashboardService(
            IncidentRepository incidentRepository,
            IncidentEventRepository incidentEventRepository,
            UserRepository userRepository,
            ShiftRepository shiftRepository,
            String analyticsUrl
    ) {
        this(incidentRepository, incidentEventRepository, userRepository, shiftRepository, analyticsUrl, "");
    }

    @Autowired
    public DashboardService(
            IncidentRepository incidentRepository,
            IncidentEventRepository incidentEventRepository,
            UserRepository userRepository,
            ShiftRepository shiftRepository,
            @Value("${app.analytics.url}") String analyticsUrl,
            @Value("${app.analytics.api-key}") String analyticsApiKey
    ) {
        this.incidentRepository = incidentRepository;
        this.incidentEventRepository = incidentEventRepository;
        this.userRepository = userRepository;
        this.shiftRepository = shiftRepository;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(2));
        requestFactory.setReadTimeout(Duration.ofSeconds(2));

        this.restClient = RestClient.builder()
                .baseUrl(analyticsUrl)
                .requestFactory(requestFactory)
                .defaultHeader("X-Analytics-Key", analyticsApiKey)
                .build();
    }

    public DashboardSummaryResponse getSummary() {
        long openIncidents = incidentRepository.countByStatusNotIn(CLOSED_STATUSES);
        long p1Open = incidentRepository.countByPriorityAndStatusNotIn(IncidentPriority.P1, CLOSED_STATUSES);

        List<Incident> openList = incidentRepository.findByStatusNotIn(CLOSED_STATUSES);

        // Open incident priority load: P1=8, P2=4, P3=2, P4=1
        double openIncidentLoad = 0.0;
        for (Incident inc : openList) {
            if (inc.getPriority() != null) {
                openIncidentLoad += switch (inc.getPriority()) {
                    case P1 -> 8.0;
                    case P2 -> 4.0;
                    case P3 -> 2.0;
                    case P4 -> 1.0;
                };
            }
        }

        // Unified Organization Threat Index (0-100) from RiskScoringService
        double threatScore = 0.0;
        if (riskScoringService != null) {
            Map<String, Object> riskSummary = riskScoringService.calculateOrganizationSummary();
            Object idx = riskSummary.get("threatIndex");
            if (idx instanceof Number n) {
                threatScore = n.doubleValue();
            }
        }
        String threatLevel = RiskScoringService.classifyThreatLevel((int) Math.round(threatScore));

        // Calculate SLA compliance (all 30-day open + closed incidents), MTTA, and MTTR
        Instant now = Instant.now();
        Instant cutoff30d = now.minus(30, ChronoUnit.DAYS);
        List<Incident> closedList = incidentRepository.findResolvedSince(cutoff30d);
        List<Incident> recentIncidents = incidentRepository.findByCreatedAtAfter(cutoff30d);

        Double mttaMinutes = null;
        long totalAckSeconds = 0;
        long acknowledgedCount = 0;

        long totalComplianceChecked = 0;
        long breachedComplianceCount = 0;

        if (recentIncidents != null) {
            for (Incident inc : recentIncidents) {
                if (inc.getCreatedAt() != null && inc.getAcknowledgedAt() != null) {
                    long sec = Duration.between(inc.getCreatedAt(), inc.getAcknowledgedAt()).toSeconds();
                    if (sec >= 0) {
                        totalAckSeconds += sec;
                        acknowledgedCount++;
                    }
                }
                if (inc.getSlaDueAt() != null) {
                    totalComplianceChecked++;
                    boolean isClosed = inc.getStatus() == IncidentStatus.RESOLVED || inc.getStatus() == IncidentStatus.CLOSED;
                    boolean isBreached = isClosed
                            ? (inc.getResolvedAt() == null || inc.getResolvedAt().isAfter(inc.getSlaDueAt()))
                            : now.isAfter(inc.getSlaDueAt());
                    if (isBreached) {
                        breachedComplianceCount++;
                    }
                }
            }
        }

        if (acknowledgedCount > 0) {
            double avgMin = ((double) totalAckSeconds / 60.0) / acknowledgedCount;
            mttaMinutes = Math.round(avgMin * 10.0) / 10.0;
        }

        Double slaCompliancePct = null;
        if (totalComplianceChecked > 0) {
            double pct = ((double) (totalComplianceChecked - breachedComplianceCount) / totalComplianceChecked) * 100.0;
            slaCompliancePct = Math.round(pct * 10.0) / 10.0;
        }

        Double mttrMinutes = null;
        if (closedList != null && !closedList.isEmpty()) {
            long totalResSeconds = 0;
            long countWithResolvedAt = 0;
            for (Incident inc : closedList) {
                if (inc.getCreatedAt() != null && inc.getResolvedAt() != null) {
                    long sec = Duration.between(inc.getCreatedAt(), inc.getResolvedAt()).toSeconds();
                    if (sec >= 0) {
                        totalResSeconds += sec;
                        countWithResolvedAt++;
                    }
                }
            }
            if (countWithResolvedAt > 0) {
                double avgMin = ((double) totalResSeconds / 60.0) / countWithResolvedAt;
                mttrMinutes = Math.round(avgMin * 10.0) / 10.0;
            }
        }

        // Unified At-risk & Breached counts (identical rule to IncidentResponse)
        long atRiskCount = 0;
        long breachedCount = 0;

        for (Incident inc : openList) {
            if (isBreached(inc, now)) {
                breachedCount++;
            } else if (isAtRisk(inc, now)) {
                atRiskCount++;
            }
        }

        DashboardSummaryResponse resp = new DashboardSummaryResponse(
                openIncidents,
                p1Open,
                threatScore,
                threatLevel,
                slaCompliancePct,
                mttrMinutes,
                mttaMinutes,
                atRiskCount,
                breachedCount
        );
        resp.setOpenIncidentLoad(openIncidentLoad);
        resp.setThreatThresholds(RiskScoringService.getThreatThresholds());
        if (assetRepository != null) {
            resp.setTotalAssets(assetRepository.countByActiveTrue());
            resp.setCriticalAssets(assetRepository.countByCriticalityAndActiveTrue(Criticality.CRITICAL));
        }
        if (playbookRepository != null) {
            resp.setTotalPlaybooks(playbookRepository.count());
        }
        if (executionRepository != null) {
            resp.setExecutedPlaybookSteps(executionRepository.countByStatus("COMPLETED"));
        }
        return resp;
    }

    private boolean isBreached(Incident inc, Instant now) {
        return inc.getSlaDueAt() != null && Duration.between(now, inc.getSlaDueAt()).getSeconds() <= 0;
    }

    private boolean isAtRisk(Incident inc, Instant now) {
        if (inc.getSlaDueAt() == null || isBreached(inc, now)) {
            return false;
        }
        long remaining = Duration.between(now, inc.getSlaDueAt()).getSeconds();
        if (remaining <= 0) {
            return false;
        }
        if (inc.getCreatedAt() != null) {
            long totalSla = Duration.between(inc.getCreatedAt(), inc.getSlaDueAt()).getSeconds();
            if (totalSla > 0) {
                return remaining <= totalSla * 0.5;
            }
        }
        return remaining <= 1800;
    }

    public DashboardTrendsResponse getTrends() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        Instant cutoff14d = today.minusDays(13).atStartOfDay(ZoneOffset.UTC).toInstant();
        List<Incident> recentIncidents = incidentRepository.findByCreatedAtAfter(cutoff14d);

        // Daily series for past 14 days
        List<DashboardTrendsResponse.TrendDataPoint> daily = new ArrayList<>();
        for (int i = 13; i >= 0; i--) {
            LocalDate targetDate = today.minusDays(i);
            Instant start = targetDate.atStartOfDay(ZoneOffset.UTC).toInstant();
            Instant end = targetDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

            long count = recentIncidents.stream()
                    .filter(inc -> !inc.getCreatedAt().isBefore(start) && inc.getCreatedAt().isBefore(end))
                    .count();
            daily.add(new DashboardTrendsResponse.TrendDataPoint(targetDate.toString(), count));
        }

        // Hourly series for past 24 hours
        List<DashboardTrendsResponse.TrendDataPoint> hourly = new ArrayList<>();
        Instant nowHour = Instant.now().truncatedTo(ChronoUnit.HOURS);
        DateTimeFormatter hourFmt = DateTimeFormatter.ofPattern("HH:00 'UTC'").withZone(ZoneOffset.UTC);

        for (int i = 23; i >= 0; i--) {
            Instant slotStart = nowHour.minus(i, ChronoUnit.HOURS);
            Instant slotEnd = slotStart.plus(1, ChronoUnit.HOURS);

            long count = recentIncidents.stream()
                    .filter(inc -> !inc.getCreatedAt().isBefore(slotStart) && inc.getCreatedAt().isBefore(slotEnd))
                    .count();
            hourly.add(new DashboardTrendsResponse.TrendDataPoint(hourFmt.format(slotStart), count));
        }

        // Priority breakdown across open incidents
        List<Incident> openList = incidentRepository.findByStatusNotIn(CLOSED_STATUSES);
        long p1 = openList.stream().filter(i -> i.getPriority() == IncidentPriority.P1).count();
        long p2 = openList.stream().filter(i -> i.getPriority() == IncidentPriority.P2).count();
        long p3 = openList.stream().filter(i -> i.getPriority() == IncidentPriority.P3).count();
        long p4 = openList.stream().filter(i -> i.getPriority() == IncidentPriority.P4).count();

        return new DashboardTrendsResponse(
                daily,
                hourly,
                new DashboardTrendsResponse.PriorityBreakdown(p1, p2, p3, p4)
        );
    }

    public List<AnalystWorkloadResponse> getWorkload() {
        List<User> analysts = userRepository.findByRole(Role.ANALYST);
        List<Incident> openIncidents = incidentRepository.findByStatusNotIn(CLOSED_STATUSES);

        // Collect all active analysts plus any distinct assignees still holding open incidents
        Map<UUID, User> userMap = new HashMap<>();
        for (User a : analysts) {
            if (a.isActive()) {
                userMap.put(a.getId(), a);
            }
        }
        for (Incident inc : openIncidents) {
            if (inc.getAssignee() != null) {
                userMap.putIfAbsent(inc.getAssignee().getId(), inc.getAssignee());
            }
        }

        List<AnalystWorkloadResponse> workloadList = new ArrayList<>();

        for (User user : userMap.values()) {
            List<Incident> userIncidents = openIncidents.stream()
                    .filter(inc -> inc.getAssignee() != null && inc.getAssignee().getId().equals(user.getId()))
                    .toList();

            long p1 = userIncidents.stream().filter(i -> i.getPriority() == IncidentPriority.P1).count();
            long p2 = userIncidents.stream().filter(i -> i.getPriority() == IncidentPriority.P2).count();
            long p3 = userIncidents.stream().filter(i -> i.getPriority() == IncidentPriority.P3).count();
            long p4 = userIncidents.stream().filter(i -> i.getPriority() == IncidentPriority.P4).count();

            double weightedLoad = (p1 * 3.0) + (p2 * 2.0) + (p3 * 1.0) + (p4 * 0.5);

            workloadList.add(new AnalystWorkloadResponse(
                    user.getId(),
                    user.getFullName(),
                    userIncidents.size(),
                    weightedLoad,
                    new DashboardTrendsResponse.PriorityBreakdown(p1, p2, p3, p4)
            ));
        }

        // Sort descending by weighted load
        workloadList.sort(Comparator.comparingDouble(AnalystWorkloadResponse::getWeightedLoad).reversed());

        return workloadList;
    }

    public List<IncidentResponse> getAtRisk() {
        List<Incident> openSorted = incidentRepository.findOpenIncidentsOrderedByDue();
        return openSorted.stream()
                .map(IncidentResponse::from)
                .filter(dto -> dto.getSlaState() == SlaState.BREACHED || dto.getSlaState() == SlaState.AT_RISK)
                .toList();
    }

    public List<DashboardEventFeedResponse> getFeed(int limit) {
        List<IncidentEvent> events = incidentEventRepository.findTop30ByOrderByCreatedAtDesc();
        int safeLimit = Math.min(Math.max(limit, 1), events.size());
        return events.subList(0, safeLimit).stream()
                .map(DashboardEventFeedResponse::from)
                .toList();
    }

    public DashboardInsightsResponse getInsights() {
        // Attempt to call Python analytics service if available
        try {
            DashboardInsightsResponse pythonInsights = restClient.get()
                    .uri("/api/insights")
                    .retrieve()
                    .body(DashboardInsightsResponse.class);

            if (pythonInsights != null && pythonInsights.isAvailable()) {
                pythonInsights.setEngineSource("FASTAPI");
                pythonInsights.setAnomalyMetric("Hourly incident rate (7-day baseline)");
                return pythonInsights;
            }
        } catch (Exception e) {
            log.debug("Python analytics service not reachable ({}), computing fallback statistics", e.getMessage());
        }

        // Statistical fallback calculation
        return computeStatisticalInsights();
    }

    private DashboardInsightsResponse computeStatisticalInsights() {
        List<DashboardInsightsResponse.VolumeAnomaly> volumeAnomalies = new ArrayList<>();
        List<DashboardInsightsResponse.CoverageGap> coverageGaps = new ArrayList<>();
        List<DashboardInsightsResponse.ResolutionStat> resolutionStats = new ArrayList<>();

        // 1. Volume Anomalies detection across recent hourly buckets
        Instant cutoff7d = Instant.now().minus(7, ChronoUnit.DAYS);
        List<Incident> past7dIncidents = incidentRepository.findByCreatedAtAfter(cutoff7d);

        if (!past7dIncidents.isEmpty()) {
            double meanPerHour = (double) past7dIncidents.size() / (7 * 24);
            // Check past 6 hours for spikes
            Instant nowHour = Instant.now().truncatedTo(ChronoUnit.HOURS);
            for (int i = 0; i < 6; i++) {
                Instant start = nowHour.minus(i, ChronoUnit.HOURS);
                Instant end = start.plus(1, ChronoUnit.HOURS);
                long count = past7dIncidents.stream()
                        .filter(inc -> !inc.getCreatedAt().isBefore(start) && inc.getCreatedAt().isBefore(end))
                        .count();

                double stdDev = Math.max(Math.sqrt(meanPerHour), 1.0);
                double zScore = (count - meanPerHour) / stdDev;
                if (zScore >= 2.0 && count > 0) {
                    volumeAnomalies.add(new DashboardInsightsResponse.VolumeAnomaly(
                            start.toString(),
                            count,
                            Math.round(meanPerHour * 10.0) / 10.0,
                            Math.round(zScore * 10.0) / 10.0
                    ));
                }
            }
        }

        // 2. Upcoming Shift Coverage Gap detection (next 7 days)
        Instant now = Instant.now();
        Instant end7d = now.plus(7, ChronoUnit.DAYS);
        List<Shift> upcomingShifts = shiftRepository.findShiftsBetween(now, end7d);

        // Check key shift windows (00:00, 08:00, 16:00) over the next 3 days
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        int[] peakHours = new int[]{0, 8, 16};

        for (int dayOffset = 0; dayOffset < 3; dayOffset++) {
            LocalDate date = today.plusDays(dayOffset);
            DayOfWeek dow = date.getDayOfWeek();

            for (int hour : peakHours) {
                Instant slotTime = date.atTime(hour, 0).toInstant(ZoneOffset.UTC);
                long scheduledCount = upcomingShifts.stream()
                        .filter(s -> !s.getStartsAt().isAfter(slotTime) && s.getEndsAt().isAfter(slotTime))
                        .count();

                double expectedLoad = (hour == 8 || hour == 16) ? 3.0 : 1.5;
                if (scheduledCount < 1) {
                    coverageGaps.add(new DashboardInsightsResponse.CoverageGap(
                            dow.toString(),
                            hour,
                            expectedLoad,
                            (int) scheduledCount
                    ));
                }
            }
        }

        // 3. Resolution Stats by category & priority
        List<Incident> resolvedList = incidentRepository.findByStatusIn(CLOSED_STATUSES);
        Map<String, List<Long>> durationsByKey = new HashMap<>();

        for (Incident inc : resolvedList) {
            if (inc.getResolvedAt() != null) {
                long minutes = Duration.between(inc.getCreatedAt(), inc.getResolvedAt()).toMinutes();
                String key = inc.getCategory() + ":" + inc.getPriority().name();
                durationsByKey.computeIfAbsent(key, k -> new ArrayList<>()).add(minutes);
            }
        }

        for (Map.Entry<String, List<Long>> entry : durationsByKey.entrySet()) {
            String[] parts = entry.getKey().split(":");
            List<Long> durations = entry.getValue();
            durations.sort(Long::compareTo);

            int size = durations.size();
            double median = durations.get(size / 2);
            double p90 = durations.get((int) Math.min(size - 1, Math.round(size * 0.9)));

            resolutionStats.add(new DashboardInsightsResponse.ResolutionStat(
                    parts[0],
                    parts[1],
                    median,
                    p90,
                    size
            ));
        }

        DashboardInsightsResponse fallback = new DashboardInsightsResponse(
                false, // available = false when analytics microservice is down
                volumeAnomalies,
                coverageGaps,
                resolutionStats
        );
        fallback.setEngineSource("LOCAL_FALLBACK");
        fallback.setAnomalyMetric("Hourly incident rate (7-day baseline)");
        return fallback;
    }

    /**
     * Single aggregate dashboard endpoint delivering core incident stats plus
     * SIEM donuts, risk index, trend line, and event_timestamp hourly volume.
     */
    public Map<String, Object> getUnifiedOverview() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("summary", getSummary());
        result.put("trends", getTrends());
        result.put("workload", getWorkload());
        result.put("atRisk", getAtRisk());
        result.put("insights", getInsights());
        result.put("feed", getFeed(20));

        // 1. Incidents by Status Donut
        Map<String, Long> incidentsByStatus = new LinkedHashMap<>();
        for (IncidentStatus st : IncidentStatus.values()) {
            incidentsByStatus.put(st.name(), 0L);
        }
        for (Incident inc : incidentRepository.findAll()) {
            incidentsByStatus.merge(inc.getStatus().name(), 1L, Long::sum);
        }
        result.put("incidentsByStatus", incidentsByStatus);

        // 2. Assets by Criticality & Cloud Provider Donuts
        Map<String, Long> assetsByCriticality = new LinkedHashMap<>();
        for (Criticality c : Criticality.values()) assetsByCriticality.put(c.name(), 0L);
        Map<String, Long> assetsByProvider = new LinkedHashMap<>();
        for (CloudProvider p : CloudProvider.values()) assetsByProvider.put(p.name(), 0L);
        if (assetRepository != null) {
            for (Asset a : assetRepository.findAll()) {
                if (a.isActive()) {
                    assetsByCriticality.merge(a.getCriticality().name(), 1L, Long::sum);
                    assetsByProvider.merge(a.getCloudProvider().name(), 1L, Long::sum);
                }
            }
        }
        result.put("assetsByCriticality", assetsByCriticality);
        result.put("assetsByProvider", assetsByProvider);

        // 3. Alerts & Vulnerabilities by Severity
        Map<String, Long> alertsBySeverity = new LinkedHashMap<>();
        alertsBySeverity.put("CRITICAL", 0L);
        alertsBySeverity.put("HIGH", 0L);
        alertsBySeverity.put("MEDIUM", 0L);
        alertsBySeverity.put("LOW", 0L);
        if (alertRepository != null) {
            for (Object[] row : alertRepository.countActiveGroupedBySeverity()) {
                alertsBySeverity.put((String) row[0], ((Number) row[1]).longValue());
            }
        }
        result.put("alertsBySeverity", alertsBySeverity);

        Map<String, Long> vulnsBySeverity = new LinkedHashMap<>();
        long distinctPackages = 0;
        if (findingRepository != null) {
            String active = VulnerabilityScannerService.STATUS_POTENTIALLY_VULNERABLE;
            vulnsBySeverity.put("CRITICAL", findingRepository.countBySeverityAndStatus("CRITICAL", active));
            vulnsBySeverity.put("HIGH", findingRepository.countBySeverityAndStatus("HIGH", active));
            vulnsBySeverity.put("MEDIUM", findingRepository.countBySeverityAndStatus("MEDIUM", active));
            vulnsBySeverity.put("LOW", findingRepository.countBySeverityAndStatus("LOW", active));
            distinctPackages = findingRepository.countDistinctVulnerableAssetPackages();
        }
        result.put("vulnsBySeverity", vulnsBySeverity);
        result.put("distinctVulnerablePackages", distinctPackages);

        // 4. Organization Risk Index & History Trend
        if (riskScoringService != null) {
            result.put("riskSummary", riskScoringService.calculateOrganizationSummary());
        }
        if (riskScoreHistoryRepository != null) {
            var hist = riskScoreHistoryRepository.findByEntityTypeAndEntityIdOrderByRecordedAtAsc("ORG", "GLOBAL");
            // Keep only the last point per 5-minute UTC bucket so x-axis labels remain unique
            Map<Long, RiskScoreHistory> dedupedBuckets = new LinkedHashMap<>();
            for (var h : hist) {
                if (h.getRecordedAt() != null) {
                    long bucket = (h.getRecordedAt().getEpochSecond() / 300L) * 300L;
                    dedupedBuckets.put(bucket, h);
                }
            }
            List<RiskScoreHistory> bucketedList = new ArrayList<>(dedupedBuckets.values());
            List<Map<String, Object>> trendPoints = new ArrayList<>();
            DateTimeFormatter fmt = DateTimeFormatter.ofPattern("HH:mm 'UTC'").withZone(ZoneOffset.UTC);
            int startIdx = Math.max(0, bucketedList.size() - 20);
            for (int i = startIdx; i < bucketedList.size(); i++) {
                var h = bucketedList.get(i);
                trendPoints.add(Map.of(
                        "time", fmt.format(h.getRecordedAt()),
                        "score", h.getScore()
                ));
            }
            result.put("riskTrend", trendPoints);
        }

        // 5. Hourly Event Volume (normal vs anomalous/blocked) by event_timestamp
        if (securityEventRepository != null) {
            Instant past24h = Instant.now().minusSeconds(86400);
            List<SecurityEvent> recentEvents = securityEventRepository.findByEventTimestampAfterOrderByEventTimestampAsc(past24h);
            DateTimeFormatter hourFmt = DateTimeFormatter.ofPattern("HH:00 'UTC'").withZone(ZoneOffset.UTC);
            Instant nowHour = Instant.now().truncatedTo(ChronoUnit.HOURS);
            Map<String, long[]> buckets = new LinkedHashMap<>();
            for (int i = 23; i >= 0; i--) {
                buckets.put(hourFmt.format(nowHour.minus(i, ChronoUnit.HOURS)), new long[]{0L, 0L});
            }
            for (SecurityEvent ev : recentEvents) {
                String k = hourFmt.format(ev.getEventTimestamp().truncatedTo(ChronoUnit.HOURS));
                long[] b = buckets.get(k);
                if (b != null) {
                    boolean anom = ev.isBlockedSource()
                            || "HIGH".equalsIgnoreCase(ev.getSeverity())
                            || "CRITICAL".equalsIgnoreCase(ev.getSeverity())
                            || "AUTH_LOGIN_FAILED".equalsIgnoreCase(ev.getEventType())
                            || "PRIVILEGE_ELEVATION".equalsIgnoreCase(ev.getEventType());
                    b[anom ? 1 : 0]++;
                }
            }
            List<Map<String, Object>> hourlyEvents = new ArrayList<>();
            for (Map.Entry<String, long[]> entry : buckets.entrySet()) {
                hourlyEvents.add(Map.of("hour", entry.getKey(), "normal", entry.getValue()[0], "anomalous", entry.getValue()[1]));
            }
            result.put("hourlyEvents", hourlyEvents);
        }

        return result;
    }
}
