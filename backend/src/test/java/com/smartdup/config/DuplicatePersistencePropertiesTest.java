package com.smartdup.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DuplicatePersistencePropertiesTest {

    @Test
    void acceptsDocumentedProductionDefaults() {
        DuplicatePersistenceProperties properties =
                new DuplicatePersistenceProperties(0.70, 50, 0.50);

        assertThat(properties.decisionThreshold()).isEqualTo(0.70);
        assertThat(properties.topK()).isEqualTo(50);
        assertThat(properties.minSimilarity()).isEqualTo(0.50);
    }

    @Test
    void rejectsInvalidDecisionThreshold() {
        assertThatThrownBy(() -> new DuplicatePersistenceProperties(1.01, 50, 0.50))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("decision-threshold");
        assertThatThrownBy(() -> new DuplicatePersistenceProperties(Double.NaN, 50, 0.50))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("decision-threshold");
    }

    @Test
    void rejectsTopKOutsideExistingRetrievalLimit() {
        assertThatThrownBy(() -> new DuplicatePersistenceProperties(0.70, 0, 0.50))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("top-k");
        assertThatThrownBy(() -> new DuplicatePersistenceProperties(0.70, 51, 0.50))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("top-k");
    }

    @Test
    void rejectsInvalidMinimumSimilarity() {
        assertThatThrownBy(() -> new DuplicatePersistenceProperties(0.70, 50, -0.01))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("min-similarity");
    }
}
