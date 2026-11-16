
package com.cloudsec.monitor.risk;

import com.cloudsec.monitor.asset.AssetRepository;
import com.cloudsec.monitor.asset.Criticality;
import com.cloudsec.monitor.incident.IncidentPriority;
import com.cloudsec.monitor.incident.IncidentRepository;
import com.cloudsec.monitor.incident.IncidentStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collection;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

class RiskScoringServiceTest {

    private IncidentRepository incidentRepository;
    private AssetRepository assetRepository;
    private RiskScoringService riskScoringService;

    @BeforeEach
    void setUp() {
        incidentRepository = mock(IncidentRepository.class);
        assetRepository = mock(AssetRepository.class);

        riskScoringService = new RiskScoringService(
                incidentRepository,
                assetRepository
        );
    }

    @Test
    void shouldCalculateRiskUsingIncidentsAndAssets() {

        when(incidentRepository.countByStatusNotIn(anyCollection()))
                .thenReturn(2L);

        when(incidentRepository.countByPriorityAndStatusNotIn(
                eq(IncidentPriority.P1), anyCollection()))
                .thenReturn(1L);

        when(incidentRepository.countByPriorityAndStatusNotIn(
                eq(IncidentPriority.P2), anyCollection()))
                .thenReturn(1L);

        when(incidentRepository.countByPriorityAndStatusNotIn(
                eq(IncidentPriority.P3), anyCollection()))
                .thenReturn(0L);

        when(incidentRepository.countByPriorityAndStatusNotIn(
                eq(IncidentPriority.P4), anyCollection()))
                .thenReturn(0L);

        when(assetRepository.countByCriticalityAndActiveTrue(
                Criticality.CRITICAL)).thenReturn(1L);

        when(assetRepository.countByCriticalityAndActiveTrue(
                Criticality.HIGH)).thenReturn(1L);

        when(assetRepository.countByCriticalityAndActiveTrue(
                Criticality.MEDIUM)).thenReturn(0L);

        when(assetRepository.countByCriticalityAndActiveTrue(
                Criticality.LOW)).thenReturn(0L);

        RiskScoringService.RiskAssessment result =
                riskScoringService.calculateRiskAssessment();

        assertEquals(87.5, result.incidentScore());
        assertEquals(87.5, result.assetCriticalityScore());
        assertEquals(87.5, result.provisionalScore());
        assertEquals(50.0, result.coveragePercentage());
        assertTrue(result.assetFactorAvailable());
        assertEquals("PARTIAL", result.assessmentStatus());
        assertEquals(
                RiskScoreCalculator.RiskCategory.CRITICAL,
                result.category()
        );
    }

    @Test
    void shouldHandleNoActiveAssets() {

        when(incidentRepository.countByStatusNotIn(anyCollection()))
                .thenReturn(1L);

        when(incidentRepository.countByPriorityAndStatusNotIn(
                eq(IncidentPriority.P1), anyCollection()))
                .thenReturn(0L);

        when(incidentRepository.countByPriorityAndStatusNotIn(
                eq(IncidentPriority.P2), anyCollection()))
                .thenReturn(0L);

        when(incidentRepository.countByPriorityAndStatusNotIn(
                eq(IncidentPriority.P3), anyCollection()))
                .thenReturn(0L);

        when(incidentRepository.countByPriorityAndStatusNotIn(
                eq(IncidentPriority.P4), anyCollection()))
                .thenReturn(1L);

        when(assetRepository.countByCriticalityAndActiveTrue(
                any(Criticality.class))).thenReturn(0L);

        RiskScoringService.RiskAssessment result =
                riskScoringService.calculateRiskAssessment();

        assertEquals(25.0, result.incidentScore());
        assertEquals(0.0, result.assetCriticalityScore());
        assertEquals(25.0, result.provisionalScore());
        assertEquals(30.0, result.coveragePercentage());
        assertFalse(result.assetFactorAvailable());
    }

    @Test
    void shouldHandleNoIncidentsAndAvailableAssets() {

        when(incidentRepository.countByStatusNotIn(anyCollection()))
                .thenReturn(0L);

        when(assetRepository.countByCriticalityAndActiveTrue(
                Criticality.CRITICAL)).thenReturn(0L);

        when(assetRepository.countByCriticalityAndActiveTrue(
                Criticality.HIGH)).thenReturn(0L);

        when(assetRepository.countByCriticalityAndActiveTrue(
                Criticality.MEDIUM)).thenReturn(1L);

        when(assetRepository.countByCriticalityAndActiveTrue(
                Criticality.LOW)).thenReturn(0L);

        RiskScoringService.RiskAssessment result =
                riskScoringService.calculateRiskAssessment();

        assertEquals(0.0, result.incidentScore());
        assertEquals(50.0, result.assetCriticalityScore());
        assertEquals(20.0, result.provisionalScore());
        assertEquals(50.0, result.coveragePercentage());
        assertTrue(result.assetFactorAvailable());
    }
}
