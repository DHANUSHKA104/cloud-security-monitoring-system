package com.cloudsec.monitor.risk;

import com.cloudsec.monitor.asset.Asset;
import com.cloudsec.monitor.asset.AssetRepository;
import com.cloudsec.monitor.asset.Criticality;
import com.cloudsec.monitor.common.exception.ApiException;
import com.cloudsec.monitor.common.exception.ErrorCode;
import com.cloudsec.monitor.detection.Alert;
import com.cloudsec.monitor.detection.AlertRepository;
import com.cloudsec.monitor.event.SecurityEventRepository;
import com.cloudsec.monitor.user.Role;
import com.cloudsec.monitor.user.User;
import com.cloudsec.monitor.user.UserRepository;
import com.cloudsec.monitor.vulnerability.VulnerabilityFindingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.*;

@Service
public class RiskScoringService {

    private static final Logger log = LoggerFactory.getLogger(RiskScoringService.class);
    private static final List<String> CLOSED_ALERT_STATUSES = List.of("RESOLVED", "CLOSED");

    private final RiskConfigRepository configRepository;
    private final RiskScoreHistoryRepository historyRepository;
    private final AssetRepository assetRepository;
    private final UserRepository userRepository;
    private final VulnerabilityFindingRepository findingRepository;
    private final AlertRepository alertRepository;
    private final SecurityEventRepository eventRepository;
    private final JdbcTemplate jdbcTemplate;

    public RiskScoringService(
            RiskConfigRepository configRepository,
            RiskScoreHistoryRepository historyRepository,
            AssetRepository assetRepository,
            UserRepository userRepository,
            VulnerabilityFindingRepository findingRepository,
            AlertRepository alertRepository,
            SecurityEventRepository eventRepository,
            JdbcTemplate jdbcTemplate
    ) {
        this.configRepository = configRepository;
        this.historyRepository = historyRepository;
        this.assetRepository = assetRepository;
        this.userRepository = userRepository;
        this.findingRepository = findingRepository;
        this.alertRepository = alertRepository;
        this.eventRepository = eventRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    public double getWeight(String key, double defaultValue) {
        return configRepository.findByConfigKey(key)
                .map(c -> c.getWeightValue().doubleValue())
                .orElse(defaultValue);
    }

    private double mapSeverityToScore(String severity) {
        if (severity == null) return 25.0;
        return switch (severity.toUpperCase()) {
            case "CRITICAL" -> 100.0;
            case "HIGH" -> 75.0;
            case "MEDIUM" -> 50.0;
            default -> 25.0; // LOW or INFO
        };
    }

    private double calculateAlertTerm(List<Alert> activeAlerts) {
        if (activeAlerts == null || activeAlerts.isEmpty()) {
            return 0.0;
        }
        double maxSev = 0.0;
        for (Alert a : activeAlerts) {
            maxSev = Math.max(maxSev, mapSeverityToScore(a.getSeverity()));
        }
        // Max active alert severity + 5 pts per additional active alert, capped at 100
        return Math.min(100.0, maxSev + Math.max(0, activeAlerts.size() - 1) * 5.0);
    }

    @Transactional
    public Map<String, Object> calculateAssetRisk(UUID assetId) {
        Asset asset = assetRepository.findById(assetId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Asset not found with ID: " + assetId));

        double wCrit = getWeight("asset.weight.criticality", 0.30);
        double wCve = getWeight("asset.weight.cve", 0.30);
        double wAlerts = getWeight("asset.weight.alerts", 0.25);
        double wAnom = getWeight("asset.weight.anomaly", 0.15);

        // 1. Criticality Score (0..100)
        double critScore = switch (asset.getCriticality()) {
            case CRITICAL -> 100.0;
            case HIGH -> 75.0;
            case MEDIUM -> 50.0;
            case LOW -> 25.0;
        };

        // 2. Max unpatched CVSS Score (0..100)
        Double maxCvss = findingRepository.getMaxCvssScoreForAsset(assetId);
        double cveScore = Math.min((maxCvss != null ? maxCvss : 0.0) * 10.0, 100.0);

        // 3. Per-asset active Alerts Score (0..100)
        List<Alert> assetAlerts = alertRepository.findByHostNameIgnoreCaseAndStatusNotIn(asset.getName(), CLOSED_ALERT_STATUSES);
        double alertScore = calculateAlertTerm(assetAlerts);

        // 4. UTC hour-of-week Z-score Anomaly Deviation (negative z clamped to 0, scaled 25x -> 0..100)
        Instant pastHour = Instant.now().minusSeconds(3600);
        long eventsLastHour = eventRepository.countByHostNameAndEventTimestampAfter(asset.getName(), pastHour);
        ZonedDateTime utcNow = ZonedDateTime.now(ZoneOffset.UTC);
        int hourOfWeek = (utcNow.getDayOfWeek().getValue() - 1) * 24 + utcNow.getHour();

        double[] baseline = queryHourlyBaseline(hourOfWeek);
        double mean = baseline[0];
        double stddev = Math.max(baseline[1], 1.0);
        double zScore = Math.max(0.0, (eventsLastHour - mean) / stddev);
        double anomScore = Math.min(100.0, zScore * 25.0);

        // Total weighted score (0..100)
        double rawScore = (wCrit * critScore) + (wCve * cveScore) + (wAlerts * alertScore) + (wAnom * anomScore);
        int finalScore = (int) Math.round(Math.min(Math.max(rawScore, 0.0), 100.0));

        saveHistoryIfChangedOrDue("ASSET", assetId.toString(), finalScore);

        Map<String, Object> breakdown = new LinkedHashMap<>();
        breakdown.put("assetId", assetId);
        breakdown.put("assetName", asset.getName());
        breakdown.put("totalScore", finalScore);
        breakdown.put("criticalityScore", critScore);
        breakdown.put("maxCvssScore", maxCvss != null ? maxCvss : 0.0);
        breakdown.put("cveScore", cveScore);
        breakdown.put("activeAlerts", assetAlerts.size());
        breakdown.put("alertScore", alertScore);
        breakdown.put("eventsLastHour", eventsLastHour);
        breakdown.put("baselineMean", Math.round(mean * 100.0) / 100.0);
        breakdown.put("zScore", Math.round(zScore * 100.0) / 100.0);
        breakdown.put("anomalyScore", Math.round(anomScore * 100.0) / 100.0);
        breakdown.put("weights", Map.of("criticality", wCrit, "cve", wCve, "alerts", wAlerts, "anomaly", wAnom));

        return breakdown;
    }

    private double[] queryHourlyBaseline(int hourOfWeek) {
        try {
            return jdbcTemplate.queryForObject(
                    "SELECT COALESCE(SUM(mean_count), 60.5), COALESCE(SQRT(SUM(stddev_count * stddev_count)), 9.5) " +
                            "FROM baseline_event_stats WHERE hour_of_week = ?",
                    (rs, rowNum) -> new double[]{rs.getDouble(1), rs.getDouble(2)},
                    hourOfWeek
            );
        } catch (Exception e) {
            return new double[]{60.5, 9.5};
        }
    }

    @Transactional
    public Map<String, Object> calculateUserRisk(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "User not found with ID: " + userId));

        double wPriv = getWeight("user.weight.privilege", 0.35);
        double wFail = getWeight("user.weight.failed_logins", 0.30);
        double wAlerts = getWeight("user.weight.alerts", 0.25);
        double wMfa = getWeight("user.weight.mfa_missing", 0.10);

        double privScore = switch (user.getRole()) {
            case ADMIN -> 100.0;
            case ANALYST -> 60.0;
            case VIEWER -> 20.0;
        };

        Instant past24h = Instant.now().minusSeconds(86400);
        long failedLogins = eventRepository.findByUsernameAndEventTypeAndWindow(user.getEmail(), "AUTH_LOGIN_FAILED", past24h).size();
        double failScore = Math.min(failedLogins * 20.0, 100.0);

        // User-scoped active alerts
        List<Alert> userAlerts = alertRepository.findByUsernameIgnoreCaseAndStatusNotIn(user.getEmail(), CLOSED_ALERT_STATUSES);
        double alertScore = calculateAlertTerm(userAlerts);

        double mfaScore = user.isMfaEnabled() ? 0.0 : 100.0;

        double rawScore = (wPriv * privScore) + (wFail * failScore) + (wAlerts * alertScore) + (wMfa * mfaScore);
        int finalScore = (int) Math.round(Math.min(Math.max(rawScore, 0.0), 100.0));

        saveHistoryIfChangedOrDue("USER", userId.toString(), finalScore);

        Map<String, Object> breakdown = new LinkedHashMap<>();
        breakdown.put("userId", userId);
        breakdown.put("email", user.getEmail());
        breakdown.put("fullName", user.getFullName());
        breakdown.put("totalScore", finalScore);
        breakdown.put("privilegeScore", privScore);
        breakdown.put("failedLogins24h", failedLogins);
        breakdown.put("failScore", failScore);
        breakdown.put("activeAlerts", userAlerts.size());
        breakdown.put("alertScore", alertScore);
        breakdown.put("mfaMissingScore", mfaScore);
        breakdown.put("weights", Map.of("privilege", wPriv, "failedLogins", wFail, "alerts", wAlerts, "mfaMissing", wMfa));

        return breakdown;
    }

    public static String classifyThreatLevel(int score) {
        if (score >= 75) return "CRITICAL";
        if (score >= 50) return "HIGH";
        if (score >= 25) return "ELEVATED";
        return "LOW";
    }

    public static Map<String, Object> getThreatThresholds() {
        Map<String, Object> thresholds = new LinkedHashMap<>();
        thresholds.put("LOW", List.of(0, 24));
        thresholds.put("ELEVATED", List.of(25, 49));
        thresholds.put("HIGH", List.of(50, 74));
        thresholds.put("CRITICAL", List.of(75, 100));
        return thresholds;
    }

    /**
     * Organization-wide Exposure Index: criticality-tier-weighted average of all active asset risk scores.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> calculateOrganizationSummary() {
        List<Asset> activeAssets = assetRepository.findAll().stream().filter(Asset::isActive).toList();
        if (activeAssets.isEmpty()) {
            Map<String, Object> empty = new LinkedHashMap<>();
            empty.put("threatIndex", 0);
            empty.put("threatLevel", classifyThreatLevel(0));
            empty.put("thresholds", getThreatThresholds());
            empty.put("formula", "Criticality-weighted average of active assets");
            empty.put("assetCount", 0);
            empty.put("topRiskAssets", List.of());
            return empty;
        }

        double weightedSum = 0.0;
        double totalWeight = 0.0;
        List<Map<String, Object>> topAssets = new ArrayList<>();

        for (Asset a : activeAssets) {
            int score = computeAssetScoreReadOnly(a);
            double tierWeight = switch (a.getCriticality()) {
                case CRITICAL -> 4.0;
                case HIGH -> 3.0;
                case MEDIUM -> 2.0;
                case LOW -> 1.0;
            };
            weightedSum += score * tierWeight;
            totalWeight += tierWeight;

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("assetId", a.getId());
            row.put("assetName", a.getName());
            row.put("criticality", a.getCriticality().name());
            row.put("score", score);
            topAssets.add(row);
        }

        topAssets.sort((a, b) -> Integer.compare((Integer) b.get("score"), (Integer) a.get("score")));
        int orgIndex = totalWeight > 0 ? (int) Math.round(weightedSum / totalWeight) : 0;

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("threatIndex", orgIndex);
        summary.put("threatLevel", classifyThreatLevel(orgIndex));
        summary.put("thresholds", getThreatThresholds());
        summary.put("formula", "Tier-weighted average across active assets (CRITICAL=4x, HIGH=3x, MEDIUM=2x, LOW=1x)");
        summary.put("assetCount", activeAssets.size());
        summary.put("topRiskAssets", topAssets.stream().limit(5).toList());
        summary.put("topRiskUsers", computeTopRiskUsersReadOnly(5));
        return summary;
    }

    private List<Map<String, Object>> computeTopRiskUsersReadOnly(int limit) {
        List<User> activeUsers = userRepository.findAll().stream().filter(User::isActive).toList();
        double wPriv = getWeight("user.weight.privilege", 0.35);
        double wFail = getWeight("user.weight.failed_logins", 0.30);
        double wAlerts = getWeight("user.weight.alerts", 0.25);
        double wMfa = getWeight("user.weight.mfa_missing", 0.10);
        Instant past24h = Instant.now().minusSeconds(86400);

        List<Map<String, Object>> rows = new ArrayList<>();
        for (User u : activeUsers) {
            double privScore = switch (u.getRole()) {
                case ADMIN -> 100.0;
                case ANALYST -> 60.0;
                case VIEWER -> 20.0;
            };
            long failedLogins = eventRepository.findByUsernameAndEventTypeAndWindow(u.getEmail(), "AUTH_LOGIN_FAILED", past24h).size();
            double failScore = Math.min(failedLogins * 20.0, 100.0);
            List<Alert> userAlerts = alertRepository.findByUsernameIgnoreCaseAndStatusNotIn(u.getEmail(), CLOSED_ALERT_STATUSES);
            double alertScore = calculateAlertTerm(userAlerts);
            double mfaScore = u.isMfaEnabled() ? 0.0 : 100.0;

            double raw = (wPriv * privScore) + (wFail * failScore) + (wAlerts * alertScore) + (wMfa * mfaScore);
            int score = (int) Math.round(Math.min(Math.max(raw, 0.0), 100.0));

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("userId", u.getId());
            item.put("fullName", u.getFullName());
            item.put("email", u.getEmail());
            item.put("role", u.getRole().name());
            item.put("score", score);
            item.put("failedLogins24h", failedLogins);
            item.put("mfaEnabled", u.isMfaEnabled());
            rows.add(item);
        }
        rows.sort((a, b) -> Integer.compare((Integer) b.get("score"), (Integer) a.get("score")));
        return rows.stream().limit(limit).toList();
    }

    private int computeAssetScoreReadOnly(Asset asset) {
        double wCrit = getWeight("asset.weight.criticality", 0.30);
        double wCve = getWeight("asset.weight.cve", 0.30);
        double wAlerts = getWeight("asset.weight.alerts", 0.25);
        double wAnom = getWeight("asset.weight.anomaly", 0.15);

        double critScore = switch (asset.getCriticality()) {
            case CRITICAL -> 100.0;
            case HIGH -> 75.0;
            case MEDIUM -> 50.0;
            case LOW -> 25.0;
        };
        Double maxCvss = findingRepository.getMaxCvssScoreForAsset(asset.getId());
        double cveScore = Math.min((maxCvss != null ? maxCvss : 0.0) * 10.0, 100.0);
        List<Alert> assetAlerts = alertRepository.findByHostNameIgnoreCaseAndStatusNotIn(asset.getName(), CLOSED_ALERT_STATUSES);
        double alertScore = calculateAlertTerm(assetAlerts);

        Instant pastHour = Instant.now().minusSeconds(3600);
        long eventsLastHour = eventRepository.countByHostNameAndEventTimestampAfter(asset.getName(), pastHour);
        ZonedDateTime utcNow = ZonedDateTime.now(ZoneOffset.UTC);
        int hourOfWeek = (utcNow.getDayOfWeek().getValue() - 1) * 24 + utcNow.getHour();
        double[] baseline = queryHourlyBaseline(hourOfWeek);
        double zScore = Math.max(0.0, (eventsLastHour - baseline[0]) / Math.max(baseline[1], 1.0));
        double anomScore = Math.min(100.0, zScore * 25.0);

        double rawScore = (wCrit * critScore) + (wCve * cveScore) + (wAlerts * alertScore) + (wAnom * anomScore);
        return (int) Math.round(Math.min(Math.max(rawScore, 0.0), 100.0));
    }

    @Scheduled(fixedRate = 300000, initialDelay = 30000)
    @Transactional
    public void snapshotOrganizationRisk() {
        try {
            Map<String, Object> summary = calculateOrganizationSummary();
            int orgScore = ((Number) summary.get("threatIndex")).intValue();
            saveHistoryIfChangedOrDue("ORG", "GLOBAL", orgScore);
        } catch (Exception e) {
            log.debug("Periodic risk snapshot skipped: {}", e.getMessage());
        }
    }

    private void saveHistoryIfChangedOrDue(String entityType, String entityId, int score) {
        RiskScoreHistory latest = historyRepository.findTop1ByEntityTypeAndEntityIdOrderByRecordedAtDesc(entityType, entityId);
        if (latest != null && latest.getRecordedAt() != null) {
            long ageSeconds = java.time.Duration.between(latest.getRecordedAt(), Instant.now()).getSeconds();
            if (ageSeconds < 290 && latest.getScore() == score) {
                return;
            }
        }
        historyRepository.save(new RiskScoreHistory(entityType, entityId, score));
    }

    @Transactional
    public void updateWeightsBatch(Map<String, Double> updates) {
        if (updates == null || updates.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Weight updates payload cannot be empty");
        }

        // Validate bounds [0.0, 1.0]
        for (Map.Entry<String, Double> entry : updates.entrySet()) {
            Double val = entry.getValue();
            if (val == null || Double.isNaN(val) || val < 0.0 || val > 1.0) {
                throw new ApiException(ErrorCode.VALIDATION_ERROR,
                        "Weight '" + entry.getKey() + "' must be between 0.00 and 1.00");
            }
        }

        // Merge with persisted values and verify group sums == 1.00
        Map<String, Double> merged = new HashMap<>();
        for (RiskConfig cfg : configRepository.findAll()) {
            merged.put(cfg.getConfigKey(), cfg.getWeightValue().doubleValue());
        }
        merged.putAll(updates);

        validateWeightGroupSum(merged, "asset.weight.", "Asset risk");
        validateWeightGroupSum(merged, "user.weight.", "User risk");

        for (Map.Entry<String, Double> entry : updates.entrySet()) {
            RiskConfig config = configRepository.findByConfigKey(entry.getKey())
                    .orElse(new RiskConfig(entry.getKey(), BigDecimal.valueOf(entry.getValue()), "Tunable risk weight"));
            config.setWeightValue(BigDecimal.valueOf(entry.getValue()));
            configRepository.save(config);
        }
        log.info("Validated and updated {} risk weights", updates.size());
    }

    private void validateWeightGroupSum(Map<String, Double> merged, String prefix, String groupLabel) {
        double sum = merged.entrySet().stream()
                .filter(e -> e.getKey().startsWith(prefix))
                .mapToDouble(Map.Entry::getValue)
                .sum();
        if (Math.abs(sum - 1.0) > 0.001) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR,
                    groupLabel + " weights must sum to 1.00 (computed sum = " + String.format("%.2f", sum) + ")");
        }
    }

    @Transactional(readOnly = true)
    public List<RiskConfig> getAllWeights() {
        return configRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<RiskScoreHistory> getHistory(String entityType, String entityId) {
        return historyRepository.findByEntityTypeAndEntityIdOrderByRecordedAtAsc(entityType, entityId);
    }
}
