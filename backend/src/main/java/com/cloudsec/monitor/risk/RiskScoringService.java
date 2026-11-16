
package com.cloudsec.monitor.risk;

import com.cloudsec.monitor.asset.AssetRepository;
import com.cloudsec.monitor.asset.Criticality;
import com.cloudsec.monitor.incident.IncidentPriority;
import com.cloudsec.monitor.incident.IncidentRepository;
import com.cloudsec.monitor.incident.IncidentStatus;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class RiskScoringService {

    private static final double INCIDENT_WEIGHT = 0.30;
    private static final double ASSET_WEIGHT = 0.20;

    private static final List<IncidentStatus> CLOSED_STATUSES =
            List.of(IncidentStatus.RESOLVED, IncidentStatus.CLOSED);

    private final IncidentRepository incidentRepository;
    private final AssetRepository assetRepository;

    public RiskScoringService(
            IncidentRepository incidentRepository,
            AssetRepository assetRepository
    ) {
        this.incidentRepository = incidentRepository;
        this.assetRepository = assetRepository;
    }

    public RiskAssessment calculateRiskAssessment() {

        double incidentScore = calculateIncidentScore();

        AssetFactor assetFactor = calculateAssetScore();

        double availableWeight = INCIDENT_WEIGHT;

        double weightedScore =
                incidentScore * INCIDENT_WEIGHT;

        if (assetFactor.available()) {
            weightedScore += assetFactor.score() * ASSET_WEIGHT;
            availableWeight += ASSET_WEIGHT;
        }

        double provisionalScore =
                availableWeight == 0
                        ? 0
                        : weightedScore / availableWeight;

        provisionalScore = round(provisionalScore);

        double coveragePercentage = round(availableWeight * 100);

        return new RiskAssessment(
                provisionalScore,
                determineCategory(provisionalScore),
                incidentScore,
                assetFactor.score(),
                assetFactor.available(),
                coveragePercentage,
                "PARTIAL"
        );
    }

    private double calculateIncidentScore() {

        long totalIncidents =
                incidentRepository.countByStatusNotIn(CLOSED_STATUSES);

        if (totalIncidents == 0) {
            return 0;
        }

        long p1 = incidentRepository.countByPriorityAndStatusNotIn(
                IncidentPriority.P1, CLOSED_STATUSES
        );

        long p2 = incidentRepository.countByPriorityAndStatusNotIn(
                IncidentPriority.P2, CLOSED_STATUSES
        );

        long p3 = incidentRepository.countByPriorityAndStatusNotIn(
                IncidentPriority.P3, CLOSED_STATUSES
        );

        long p4 = incidentRepository.countByPriorityAndStatusNotIn(
                IncidentPriority.P4, CLOSED_STATUSES
        );

        double totalPriorityScore =
                (p1 * 100.0)
                        + (p2 * 75.0)
                        + (p3 * 50.0)
                        + (p4 * 25.0);

        return round(totalPriorityScore / totalIncidents);
    }

    private AssetFactor calculateAssetScore() {

        long critical = assetRepository.countByCriticalityAndActiveTrue(
                Criticality.CRITICAL
        );

        long high = assetRepository.countByCriticalityAndActiveTrue(
                Criticality.HIGH
        );

        long medium = assetRepository.countByCriticalityAndActiveTrue(
                Criticality.MEDIUM
        );

        long low = assetRepository.countByCriticalityAndActiveTrue(
                Criticality.LOW
        );

        long totalAssets = critical + high + medium + low;

        if (totalAssets == 0) {
            return new AssetFactor(0, false);
        }

        double totalCriticalityScore =
                (critical * 100.0)
                        + (high * 75.0)
                        + (medium * 50.0)
                        + (low * 25.0);

        return new AssetFactor(
                round(totalCriticalityScore / totalAssets),
                true
        );
    }

    private RiskScoreCalculator.RiskCategory determineCategory(double score) {

        if (score < 25) {
            return RiskScoreCalculator.RiskCategory.LOW;
        }

        if (score < 50) {
            return RiskScoreCalculator.RiskCategory.MEDIUM;
        }

        if (score < 75) {
            return RiskScoreCalculator.RiskCategory.HIGH;
        }

        return RiskScoreCalculator.RiskCategory.CRITICAL;
    }

    private double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private record AssetFactor(double score, boolean available) {}

    public record RiskAssessment(
            double provisionalScore,
            RiskScoreCalculator.RiskCategory category,
            double incidentScore,
            double assetCriticalityScore,
            boolean assetFactorAvailable,
            double coveragePercentage,
            String assessmentStatus
    ) {}
}
