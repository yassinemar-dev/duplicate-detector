package com.smartdup.calibration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class ProxyEmbeddingServiceTest {

    private final ProxyEmbeddingService service = new ProxyEmbeddingService();

    @Test
    void producesDeterministic768DimensionalVectors() {
        float[] first = service.embed("name: ahmed benali email: ahmed@example.ma");
        float[] second = service.embed("name: ahmed benali email: ahmed@example.ma");

        assertThat(first).hasSize(ProxyEmbeddingService.DIMENSIONS);
        assertThat(first).containsExactly(second);
    }

    @Test
    void identicalTextHasSimilarityOne() {
        assertThat(service.similarity(
                service.embed("name: ahmed benali address: 12 rue atlas"),
                service.embed("name: ahmed benali address: 12 rue atlas")))
                .isCloseTo(1.0, within(1e-6));
    }

    @Test
    void differentTextHasLowerSimilarity() {
        double similarity = service.similarity(
                service.embed("name: ahmed benali address: 12 rue atlas"),
                service.embed("name: zineb ouazzani address: 45 avenue hassan ii"));

        assertThat(similarity).isBetween(0.0, 0.999);
    }

    @Test
    void blankTextProducesZeroVectorAndZeroSimilarity() {
        float[] blank = service.embed("   ");

        assertThat(blank).hasSize(ProxyEmbeddingService.DIMENSIONS);
        assertThat(blank).containsOnly(0.0f);
        assertThat(service.similarity(blank, service.embed("name: ahmed benali"))).isZero();
        assertThat(service.similarity(null, null)).isZero();
    }
}
