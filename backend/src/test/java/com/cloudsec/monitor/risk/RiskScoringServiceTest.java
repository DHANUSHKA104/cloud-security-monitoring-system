
package com.cloudsec.monitor.risk;

import com.cloudsec.monitor.asset.AssetRepository;
import com.cloudsec.monitor.asset.Criticality;
import com.cloudsec.monitor.compliance.ComplianceGapRepository;
import com.cloudsec.monitor.compliance.ComplianceSeverity;
import com.cloudsec.monitor.incident.IncidentPriority;
import com.cloudsec.monitor.incident.IncidentRepository;
import com.cloudsec.monitor.vulnerability.VulnerabilityRepository;
import com.cloudsec.monitor.vulnerability.VulnerabilitySeverity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("RiskScoringService unit tests")
class RiskScoringServiceTest {

    @Mock
    private IncidentRepository incidentRepository;

    @Mock
    private AssetRepository assetRepository;

    @Mock
    private VulnerabilityRepository vulnerabilityRepository;

    @Mock
    private ComplianceGapRepository complianceGapRepository;

    @InjectMocks
    private RiskScoringService service;

    private void setUpEmptyEnvironment() {

        when(incidentRepository.countByPriorityAndStatusNotIn(
                any(IncidentPriority.class), any()))
                .thenReturn(0L);

        when(assetRepository.countByCriticalityAndActiveTrue(
                any(Criticality.class)))
                .thenReturn(0L);

        when(vulnerabilityRepository.countBySeverityGlobal(any()))
                .thenReturn(List.of());

        when(complianceGapRepository.countBySeverityGlobal(any()))
                .thenReturn(List.of());
    }

    @Test
    @DisplayName("Empty environment produces zero risk score")
    void emptyEnvironment_zeroScore() {

        setUpEmptyEnvironment();

        RiskScoringService.RiskAssessment result =
                service.calculateRiskAssessment();

        assertThat(result.provisionalScore()).isEqualTo(0.0);
        assertThat(result.category())
                .isEqualTo(RiskScoreCalculator.RiskCategory.LOW);
    }

    @Test
    @DisplayName("Single CRITICAL vulnerability increases risk score")
    void singleCriticalVulnerability_raisesScore() {

        setUpEmptyEnvironment();

        when(vulnerabilityRepository.countBySeverityGlobal(any()))
                .thenReturn(List.<Object[]>of(
                        new Object[]{VulnerabilitySeverity.CRITICAL, 1L}
                ));

        RiskScoringService.RiskAssessment result =
                service.calculateRiskAssessment();

        assertThat(result.vulnerabilityScore()).isGreaterThan(0.0);
        assertThat(result.provisionalScore()).isGreaterThan(0.0);
    }

    @Test
    @DisplayName("P1 incident increases risk score")
    void p1Incident_raisesScore() {

        setUpEmptyEnvironment();

        when(incidentRepository.countByPriorityAndStatusNotIn(
                eq(IncidentPriority.P1), any()))
                .thenReturn(1L);

        RiskScoringService.RiskAssessment result =
                service.calculateRiskAssessment();

        assertThat(result.incidentScore()).isGreaterThan(0.0);
        assertThat(result.provisionalScore()).isGreaterThan(0.0);
    }

    @Test
    @DisplayName("CRITICAL asset criticality score is 100")
    void criticalAssetOnly_criticalityScore100() {

        setUpEmptyEnvironment();

        when(assetRepository.countByCriticalityAndActiveTrue(
                Criticality.CRITICAL))
                .thenReturn(1L);

        RiskScoringService.RiskAssessment result =
                service.calculateRiskAssessment();

        assertThat(result.assetCriticalityScore()).isEqualTo(100.0);
    }

    @Test
    @DisplayName("LOW criticality score is less than CRITICAL score")
    void lowCriticalityLessThanCritical() {

        setUpEmptyEnvironment();

        when(assetRepository.countByCriticalityAndActiveTrue(
                Criticality.LOW))
                .thenReturn(1L);

        RiskScoringService.RiskAssessment lowResult =
                service.calculateRiskAssessment();

        when(assetRepository.countByCriticalityAndActiveTrue(
                Criticality.LOW))
                .thenReturn(0L);

        when(assetRepository.countByCriticalityAndActiveTrue(
                Criticality.CRITICAL))
                .thenReturn(1L);

        RiskScoringService.RiskAssessment criticalResult =
                service.calculateRiskAssessment();

        assertThat(lowResult.assetCriticalityScore())
                .isLessThan(criticalResult.assetCriticalityScore());
    }

    @Test
    @DisplayName("Score never exceeds 100 under extreme load")
    void extremeLoad_scoreNeverExceeds100() {

        setUpEmptyEnvironment();

        when(incidentRepository.countByPriorityAndStatusNotIn(
                eq(IncidentPriority.P1), any()))
                .thenReturn(1000L);

        when(assetRepository.countByCriticalityAndActiveTrue(
                Criticality.CRITICAL))
                .thenReturn(500L);

        when(vulnerabilityRepository.countBySeverityGlobal(any()))
                .thenReturn(List.<Object[]>of(
                        new Object[]{VulnerabilitySeverity.CRITICAL, 500L}
                ));

        when(complianceGapRepository.countBySeverityGlobal(any()))
                .thenReturn(List.<Object[]>of(
                        new Object[]{ComplianceSeverity.CRITICAL, 500L}
                ));

        RiskScoringService.RiskAssessment result =
                service.calculateRiskAssessment();

        assertThat(result.provisionalScore()).isBetween(0.0, 100.0);
    }

    @Test
    @DisplayName("Mixed severity vulnerabilities produce a proportional score")
    void mixedVulnerabilities_proportionalScore() {

        setUpEmptyEnvironment();

        when(vulnerabilityRepository.countBySeverityGlobal(any()))
                .thenReturn(List.<Object[]>of(
                        new Object[]{VulnerabilitySeverity.HIGH, 2L},
                        new Object[]{VulnerabilitySeverity.MEDIUM, 5L},
                        new Object[]{VulnerabilitySeverity.LOW, 10L}
                ));

        RiskScoringService.RiskAssessment result =
                service.calculateRiskAssessment();

        assertThat(result.vulnerabilityScore())
                .isBetween(50.0, 80.0);
    }

    @Test
    @DisplayName("Risk calculator produces the correct weighted sum")
    void calculator_weightedSum() {

        RiskScoreCalculator calculator = new RiskScoreCalculator();

        RiskScoreCalculator.RiskResult result =
                calculator.calculate(
                        new RiskScoreCalculator.RiskInput(
                                80.0, 60.0, 50.0, 40.0
                        )
                );

        assertThat(result.totalScore()).isEqualTo(62.0);

        assertThat(result.category())
                .isEqualTo(RiskScoreCalculator.RiskCategory.HIGH);
    }

    @Test
    @DisplayName("CRITICAL compliance gap increases risk score")
    void criticalComplianceGap_raisesScore() {

        setUpEmptyEnvironment();

        when(complianceGapRepository.countBySeverityGlobal(any()))
                .thenReturn(List.<Object[]>of(
                        new Object[]{ComplianceSeverity.CRITICAL, 3L}
                ));

        RiskScoringService.RiskAssessment result =
                service.calculateRiskAssessment();

        assertThat(result.complianceScore()).isGreaterThan(0.0);
        assertThat(result.provisionalScore()).isGreaterThan(0.0);
    }
}
