package com.smartdup.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Opt-in integration test against a live Ollama instance.
 *
 * <p>Run with {@code OLLAMA_INTEGRATION_TEST=true} and a reachable
 * {@code OLLAMA_BASE_URL}; the model {@code nomic-embed-text} must be pulled.
 * It is skipped in the default suite so ordinary builds do not require
 * Ollama.</p>
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "OLLAMA_INTEGRATION_TEST", matches = "true")
class OllamaEmbeddingIntegrationTest {

    @Autowired
    private EmbeddingService embeddingService;

    @Test
    void generatesReal768DimensionalVector() {
        float[] vector = embeddingService.embed("""
                name: lucie marie
                email: lucie.marie@laposte.net
                phone: 0228179413
                address: chemin de moulin
                city: paris
                """.stripTrailing());

        assertThat(vector).hasSize(768);
        double norm = Math.sqrt(Arrays.stream(toDoubleArray(vector)).map(value -> value * value).sum());
        assertThat(norm).isBetween(0.95, 1.05);

        long nonZero = 0;
        for (float value : vector) {
            if (value != 0.0f) {
                nonZero++;
            }
        }
        assertThat(nonZero).isPositive();
    }

    private static double[] toDoubleArray(float[] values) {
        double[] result = new double[values.length];
        for (int i = 0; i < values.length; i++) {
            result[i] = values[i];
        }
        return result;
    }
}
