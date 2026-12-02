package com.cloudsec.monitor.monitoring;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SystemMonitoringServiceTest {

    @Mock
    private SystemMetricRepository repository;

    @InjectMocks
    private SystemMonitoringService monitoringService;

    @Test
    void collectAndSave_CapturesHostTelemetryWithinValidBounds() {
        when(repository.save(any(SystemMetric.class))).thenAnswer(inv -> inv.getArgument(0));

        SystemMetric metric = monitoringService.collectAndSave();

        assertNotNull(metric);
        assertNotNull(metric.getHostname());
        assertFalse(metric.getHostname().isBlank());
        assertTrue(metric.getCpuPercent() >= 0.0 && metric.getCpuPercent() <= 100.0);
        assertTrue(metric.getRamPercent() >= 0.0 && metric.getRamPercent() <= 100.0);
        assertTrue(metric.getDiskPercent() >= 0.0 && metric.getDiskPercent() <= 100.0);
        assertTrue(metric.getTotalRamBytes() > 0);
        assertTrue(List.of("NORMAL", "HIGH_USAGE").contains(metric.getStatus()));
        assertNotNull(metric.getRecordedAt());
        verify(repository).save(any(SystemMetric.class));
    }
}
