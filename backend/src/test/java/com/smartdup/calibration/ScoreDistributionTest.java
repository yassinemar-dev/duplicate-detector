package com.smartdup.calibration;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class ScoreDistributionTest {

    @Test
    void computesSummaryStatistics() {
        ScoreDistribution distribution = ScoreDistribution.of(
                List.of(0.1, 0.2, 0.3, 0.4, 0.5));

        assertThat(distribution.count()).isEqualTo(5);
        assertThat(distribution.min()).isEqualTo(0.1);
        assertThat(distribution.max()).isEqualTo(0.5);
        assertThat(distribution.mean()).isCloseTo(0.3, within(1e-12));
        assertThat(distribution.median()).isCloseTo(0.3, within(1e-12));
        assertThat(distribution.p25()).isCloseTo(0.2, within(1e-12));
        assertThat(distribution.p75()).isCloseTo(0.4, within(1e-12));
    }

    @Test
    void interpolatesPercentilesBetweenSamples() {
        ScoreDistribution distribution = ScoreDistribution.of(List.of(0.0, 1.0));

        assertThat(distribution.p25()).isCloseTo(0.25, within(1e-12));
        assertThat(distribution.median()).isCloseTo(0.5, within(1e-12));
        assertThat(distribution.p75()).isCloseTo(0.75, within(1e-12));
    }

    @Test
    void handlesEmptyInputSafely() {
        ScoreDistribution distribution = ScoreDistribution.of(List.of());

        assertThat(distribution.count()).isZero();
        assertThat(distribution.min()).isZero();
        assertThat(distribution.max()).isZero();
        assertThat(distribution.mean()).isZero();
        assertThat(distribution.median()).isZero();
        assertThat(distribution.p25()).isZero();
        assertThat(distribution.p75()).isZero();
    }
}
