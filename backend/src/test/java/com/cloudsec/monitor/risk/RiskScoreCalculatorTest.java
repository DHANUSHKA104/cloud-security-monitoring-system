
package com.cloudsec.monitor.risk;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RiskScoreCalculatorTest {

    private final RiskScoreCalculator calculator =
            new RiskScoreCalculator();

    @Test
    void shouldCalculateCriticalRisk() {

        var input = new RiskScoreCalculator.RiskInput(
                100, 100, 100, 100
        );

        var result = calculator.calculate(input);

        assertEquals(100.0, result.totalScore());
        assertEquals(
                RiskScoreCalculator.RiskCategory.CRITICAL,
                result.category()
        );
    }

    @Test
    void shouldCalculateLowRisk() {

        var input = new RiskScoreCalculator.RiskInput(
                0, 0, 0, 0
        );

        var result = calculator.calculate(input);

        assertEquals(0.0, result.totalScore());
        assertEquals(
                RiskScoreCalculator.RiskCategory.LOW,
                result.category()
        );
    }

    @Test
    void shouldCalculateWeightedScoreCorrectly() {

        var input = new RiskScoreCalculator.RiskInput(
                80, 60, 50, 40
        );

        var result = calculator.calculate(input);

        // (80 * 0.35) + (60 * 0.30)
        // + (50 * 0.20) + (40 * 0.15) = 62

        assertEquals(62.0, result.totalScore());
        assertEquals(
                RiskScoreCalculator.RiskCategory.HIGH,
                result.category()
        );
    }

    @Test
    void shouldClassifyMediumRiskAt25() {

        var input = new RiskScoreCalculator.RiskInput(
                25, 25, 25, 25
        );

        var result = calculator.calculate(input);

        assertEquals(25.0, result.totalScore());
        assertEquals(
                RiskScoreCalculator.RiskCategory.MEDIUM,
                result.category()
        );
    }

    @Test
    void shouldClassifyHighRiskAt50() {

        var input = new RiskScoreCalculator.RiskInput(
                50, 50, 50, 50
        );

        var result = calculator.calculate(input);

        assertEquals(50.0, result.totalScore());
        assertEquals(
                RiskScoreCalculator.RiskCategory.HIGH,
                result.category()
        );
    }

    @Test
    void shouldRejectScoresOutsideRange() {

        var input = new RiskScoreCalculator.RiskInput(
                110, 50, 50, 50
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> calculator.calculate(input)
        );
    }

    @Test
    void shouldRejectNaNScore() {

        var input = new RiskScoreCalculator.RiskInput(
                Double.NaN, 50, 50, 50
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> calculator.calculate(input)
        );
    }
}
