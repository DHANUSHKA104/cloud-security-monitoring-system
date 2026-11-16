
package com.cloudsec.monitor.risk;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public class RiskScoreCalculator {

    private static final double VULNERABILITY_WEIGHT = 0.35;
    private static final double INCIDENT_WEIGHT = 0.30;
    private static final double ASSET_WEIGHT = 0.20;
    private static final double COMPLIANCE_WEIGHT = 0.15;

    public enum RiskCategory {
        LOW,
        MEDIUM,
        HIGH,
        CRITICAL
    }

    public record RiskInput(
            double vulnerabilityScore,
            double incidentScore,
            double assetCriticalityScore,
            double complianceGapScore
    ) {}

    public record RiskResult(
            double totalScore,
            RiskCategory category,
            Map<String, Double> factorBreakdown
    ) {}

    public RiskResult calculate(RiskInput input) {

        if (input == null) {
            throw new IllegalArgumentException("Risk input cannot be null");
        }

        validateScore("Vulnerability", input.vulnerabilityScore());
        validateScore("Incident", input.incidentScore());
        validateScore("Asset criticality", input.assetCriticalityScore());
        validateScore("Compliance gap", input.complianceGapScore());

        double vulnerabilityContribution =
                input.vulnerabilityScore() * VULNERABILITY_WEIGHT;

        double incidentContribution =
                input.incidentScore() * INCIDENT_WEIGHT;

        double assetContribution =
                input.assetCriticalityScore() * ASSET_WEIGHT;

        double complianceContribution =
                input.complianceGapScore() * COMPLIANCE_WEIGHT;

        double rawScore =
                vulnerabilityContribution
                        + incidentContribution
                        + assetContribution
                        + complianceContribution;

        double finalScore = Math.round(rawScore * 100.0) / 100.0;

        Map<String, Double> breakdown = new LinkedHashMap<>();
        breakdown.put("vulnerability", round(vulnerabilityContribution));
        breakdown.put("incident", round(incidentContribution));
        breakdown.put("assetCriticality", round(assetContribution));
        breakdown.put("complianceGap", round(complianceContribution));

        return new RiskResult(
                finalScore,
                determineCategory(finalScore),
                Collections.unmodifiableMap(breakdown)
        );
    }

    private RiskCategory determineCategory(double score) {

        if (score < 25) {
            return RiskCategory.LOW;
        }

        if (score < 50) {
            return RiskCategory.MEDIUM;
        }

        if (score < 75) {
            return RiskCategory.HIGH;
        }

        return RiskCategory.CRITICAL;
    }

    private void validateScore(String factor, double score) {

        if (!Double.isFinite(score) || score < 0 || score > 100) {
            throw new IllegalArgumentException(
                    factor + " score must be between 0 and 100"
            );
        }
    }

    private double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
