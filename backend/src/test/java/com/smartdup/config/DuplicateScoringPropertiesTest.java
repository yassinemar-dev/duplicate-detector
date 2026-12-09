package com.smartdup.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DuplicateScoringPropertiesTest {

    @Test
    void acceptsDefaultWeightsAndThresholds() {
        DuplicateScoringProperties properties =
                new DuplicateScoringProperties(0.60, 0.15, 0.10, 0.10, 0.05, 0.85, 0.70);

        assertThat(properties.embeddingWeight()).isEqualTo(0.60);
        assertThat(properties.nameWeight()).isEqualTo(0.15);
        assertThat(properties.emailWeight()).isEqualTo(0.10);
        assertThat(properties.phoneWeight()).isEqualTo(0.10);
        assertThat(properties.addressWeight()).isEqualTo(0.05);
        assertThat(properties.highThreshold()).isEqualTo(0.85);
        assertThat(properties.mediumThreshold()).isEqualTo(0.70);
    }

    @Test
    void rejectsWeightsThatDoNotSumToOne() {
        assertThatThrownBy(() ->
                new DuplicateScoringProperties(0.60, 0.20, 0.10, 0.10, 0.05, 0.85, 0.70))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must sum to 1.0");

        assertThatThrownBy(() ->
                new DuplicateScoringProperties(0.50, 0.15, 0.10, 0.10, 0.05, 0.85, 0.70))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must sum to 1.0");
    }

    @Test
    void rejectsNegativeOrNonFiniteWeights() {
        assertThatThrownBy(() ->
                new DuplicateScoringProperties(0.65, -0.05, 0.10, 0.10, 0.20, 0.85, 0.70))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("non-negative");

        assertThatThrownBy(() ->
                new DuplicateScoringProperties(Double.NaN, 0.15, 0.10, 0.10, 0.65, 0.85, 0.70))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("non-negative");
    }

    @Test
    void rejectsThresholdsOutsideUnitRange() {
        assertThatThrownBy(() ->
                new DuplicateScoringProperties(0.60, 0.15, 0.10, 0.10, 0.05, 1.10, 0.70))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("between 0.0 and 1.0");

        assertThatThrownBy(() ->
                new DuplicateScoringProperties(0.60, 0.15, 0.10, 0.10, 0.05, 0.85, -0.10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("between 0.0 and 1.0");
    }

    @Test
    void rejectsMediumThresholdAboveHighThreshold() {
        assertThatThrownBy(() ->
                new DuplicateScoringProperties(0.60, 0.15, 0.10, 0.10, 0.05, 0.70, 0.85))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("mediumThreshold must be less than or equal to highThreshold");
    }
}
