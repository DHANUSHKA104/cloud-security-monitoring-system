package com.cloudsec.monitor.risk;

import com.cloudsec.monitor.asset.Asset;
import com.cloudsec.monitor.asset.AssetRepository;
import com.cloudsec.monitor.asset.Criticality;
import com.cloudsec.monitor.compliance.ComplianceGapRepository;
import com.cloudsec.monitor.compliance.ComplianceSeverity;
import com.cloudsec.monitor.compliance.ComplianceStatus;
import com.cloudsec.monitor.incident.IncidentPriority;
import com.cloudsec.monitor.incident.IncidentRepository;
import com.cloudsec.monitor.incident.IncidentStatus;
import com.cloudsec.monitor.vulnerability.VulnerabilityRepository;
import com.cloudsec.monitor.vulnerability.VulnerabilitySeverity;
import com.cloudsec.monitor.vulnerability.VulnerabilityStatus;
import org.springframework.stereotype.Service;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
public class RiskScoringService {

    // ── weights ──────────────────────────────────────────────────────────────
    private static final double VULNERABILITY_WEIGHT = 0.35;
    private static final double INCIDENT_WEIGHT      = 0.30;
    private static final double ASSET_WEIGHT         = 0.20;
    private static final double COMPLIANCE_WEIGHT    = 0.15;

    // ── exponential decay λ values ──────────────────────────────────────────
    private static final double LAMBDA_VULN       = 45.0;
    private static final double LAMBDA_INCIDENT   = 40.0;
    private static final double LAMBDA_COMPLIANCE = 40.0;

    // ── criticality fixed map ────────────────────────────────────────────────
    private static final Map<Criticality, Double> CRITICALITY_SCORE_MAP = new EnumMap<>(Criticality.class);
    static {
        CRITICALITY_SCORE_MAP.put(Criticality.CRITICAL, 100.0);
        CRITICALITY_SCORE_MAP.put(Criticality.HIGH,      70.0);
        CRITICALITY_SCORE_MAP.put(Criticality.MEDIUM,    40.0);
        CRITICALITY_SCORE_MAP.put(Criticality.LOW,       15.0);
    }

    private static final List<IncidentStatus>     CLOSED_INCIDENT_STATUSES =
            List.of(IncidentStatus.RESOLVED, IncidentStatus.CLOSED);
    private static final List<VulnerabilityStatus> RESOLVED_VULN_STATUSES =
            List.of(VulnerabilityStatus.RESOLVED);
    private static final List<ComplianceStatus>    RESOLVED_COMP_STATUSES =
            List.of(ComplianceStatus.RESOLVED);

    // ── repositories ─────────────────────────────────────────────────────────
    private final IncidentRepository       incidentRepository;
    private final AssetRepository          assetRepository;
    private final VulnerabilityRepository  vulnerabilityRepository;
    private final ComplianceGapRepository  complianceGapRepository;

    public RiskScoringService(
            IncidentRepository incidentRepository,
            AssetRepository assetRepository,
            VulnerabilityRepository vulnerabilityRepository,
            ComplianceGapRepository complianceGapRepository
    ) {
        this.incidentRepository      = incidentRepository;
        this.assetRepository         = assetRepository;
        this.vulnerabilityRepository = vulnerabilityRepository;
        this.complianceGapRepository = complianceGapRepository;
    }

    // ── public API ───────────────────────────────────────────────────────────

    /**
     * Full 4-factor organisation risk assessment.
     */
    public RiskAssessment calculateRiskAssessment() {

        double vulnScore       = calculateGlobalVulnerabilityScore();
        double incidentScore   = calculateIncidentScore();
        double criticalityScore= calculateAssetCriticalityScore();
        double complianceScore = calculateGlobalComplianceScore();

        RiskScoreCalculator calculator = new RiskScoreCalculator();
        RiskScoreCalculator.RiskResult result = calculator.calculate(
                new RiskScoreCalculator.RiskInput(
                        vulnScore,
                        incidentScore,
                        criticalityScore,
                        complianceScore
                )
        );

        return new RiskAssessment(
                result.totalScore(),
                result.category(),
                vulnScore,
                incidentScore,
                criticalityScore,
                complianceScore,
                100.0,          // all 4 factors available
                "COMPLETE"
        );
    }

    // ── factor calculations ──────────────────────────────────────────────────

    private double calculateGlobalVulnerabilityScore() {
        List<Object[]> rows = vulnerabilityRepository.countBySeverityGlobal(RESOLVED_VULN_STATUSES);
        Map<VulnerabilitySeverity, Long> counts = parseSeverityCounts(rows, VulnerabilitySeverity.class);

        double raw = 25.0 * counts.getOrDefault(VulnerabilitySeverity.CRITICAL, 0L)
                   + 10.0 * counts.getOrDefault(VulnerabilitySeverity.HIGH,     0L)
                   +  4.0 * counts.getOrDefault(VulnerabilitySeverity.MEDIUM,   0L)
                   +  1.0 * counts.getOrDefault(VulnerabilitySeverity.LOW,      0L);

        return exponentialDecay(raw, LAMBDA_VULN);
    }

    private double calculateIncidentScore() {
        long p1 = incidentRepository.countByPriorityAndStatusNotIn(IncidentPriority.P1, CLOSED_INCIDENT_STATUSES);
        long p2 = incidentRepository.countByPriorityAndStatusNotIn(IncidentPriority.P2, CLOSED_INCIDENT_STATUSES);
        long p3 = incidentRepository.countByPriorityAndStatusNotIn(IncidentPriority.P3, CLOSED_INCIDENT_STATUSES);
        long p4 = incidentRepository.countByPriorityAndStatusNotIn(IncidentPriority.P4, CLOSED_INCIDENT_STATUSES);

        double raw = 35.0 * p1 + 18.0 * p2 + 8.0 * p3 + 2.0 * p4;
        return exponentialDecay(raw, LAMBDA_INCIDENT);
    }

    private double calculateAssetCriticalityScore() {
        long critical = assetRepository.countByCriticalityAndActiveTrue(Criticality.CRITICAL);
        long high     = assetRepository.countByCriticalityAndActiveTrue(Criticality.HIGH);
        long medium   = assetRepository.countByCriticalityAndActiveTrue(Criticality.MEDIUM);
        long low      = assetRepository.countByCriticalityAndActiveTrue(Criticality.LOW);
        long total    = critical + high + medium + low;

        if (total == 0) return 0.0;

        double weightedSum =
                CRITICALITY_SCORE_MAP.get(Criticality.CRITICAL) * critical
              + CRITICALITY_SCORE_MAP.get(Criticality.HIGH)     * high
              + CRITICALITY_SCORE_MAP.get(Criticality.MEDIUM)   * medium
              + CRITICALITY_SCORE_MAP.get(Criticality.LOW)      * low;

        return round(weightedSum / total);
    }

    private double calculateGlobalComplianceScore() {
        List<Object[]> rows = complianceGapRepository.countBySeverityGlobal(RESOLVED_COMP_STATUSES);
        Map<ComplianceSeverity, Long> counts = parseSeverityCounts(rows, ComplianceSeverity.class);

        double raw = 25.0 * counts.getOrDefault(ComplianceSeverity.CRITICAL, 0L)
                   + 12.0 * counts.getOrDefault(ComplianceSeverity.HIGH,     0L)
                   +  5.0 * counts.getOrDefault(ComplianceSeverity.MEDIUM,   0L)
                   +  1.0 * counts.getOrDefault(ComplianceSeverity.LOW,      0L);

        return exponentialDecay(raw, LAMBDA_COMPLIANCE);
    }

    // ── utilities ────────────────────────────────────────────────────────────

    /**
     * Normalises a raw score using the formula: 100 × (1 − e^(−raw/λ)).
     * Returns 0 when raw is 0, and approaches 100 asymptotically.
     */
    private double exponentialDecay(double raw, double lambda) {
        if (raw <= 0) return 0.0;
        return round(100.0 * (1.0 - Math.exp(-raw / lambda)));
    }

    private double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    @SuppressWarnings("unchecked")
    private <E extends Enum<E>> Map<E, Long> parseSeverityCounts(
            List<Object[]> rows, Class<E> enumClass
    ) {
        Map<E, Long> map = new EnumMap<>(enumClass);
        for (Object[] row : rows) {
            E key   = (E) row[0];
            Long cnt = ((Number) row[1]).longValue();
            map.put(key, cnt);
        }
        return map;
    }

    // ── public records ───────────────────────────────────────────────────────

    public record RiskAssessment(
            double provisionalScore,
            RiskScoreCalculator.RiskCategory category,
            double vulnerabilityScore,
            double incidentScore,
            double assetCriticalityScore,
            double complianceScore,
            double coveragePercentage,
            String assessmentStatus
    ) {}
}
