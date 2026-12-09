package com.smartdup.service;

import com.smartdup.exception.BadRequestException;
import com.smartdup.exception.EmbeddingDimensionMismatchException;
import com.smartdup.exception.EmbeddingUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingOptions;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;

/**
 * Thin, validated adapter around Spring AI's {@link EmbeddingModel}.
 *
 * <p>It pins the configured model on every request, verifies that the returned
 * vector has exactly the configured dimension, and translates transport errors
 * into explicit domain exceptions. The previous active embedding is never
 * changed if this method throws.</p>
 */
@Service
public class EmbeddingService {

    private static final Logger log = LoggerFactory.getLogger(EmbeddingService.class);

    private final EmbeddingModel embeddingModel;
    private final String model;
    private final int expectedDimensions;

    public EmbeddingService(EmbeddingModel embeddingModel,
                            @Value("${app.embedding.model}") String model,
                            @Value("${app.embedding.dimensions}") int expectedDimensions) {
        this.embeddingModel = embeddingModel;
        this.model = model;
        this.expectedDimensions = expectedDimensions;
    }

    /**
     * Embeds one canonical text and returns a vector of exactly
     * {@code app.embedding.dimensions} floats.
     */
    public float[] embed(String text) {
        if (!StringUtils.hasText(text)) {
            throw new BadRequestException("Embedding text must not be blank");
        }

        try {
            EmbeddingResponse response = embeddingModel.call(new EmbeddingRequest(
                    List.of(text),
                    EmbeddingOptions.builder().model(model).build()));
            float[] vector = extractVector(response);
            validateDimensions(vector);
            return vector;
        } catch (BadRequestException | EmbeddingDimensionMismatchException ex) {
            throw ex;
        } catch (ResourceAccessException ex) {
            log.warn("Ollama embedding request failed for model {}: {}", model, ex.getMessage());
            throw new EmbeddingUnavailableException(
                    "Ollama embedding service is unavailable (connection error or timeout)", ex);
        } catch (RestClientResponseException ex) {
            log.warn("Ollama embedding request failed for model {} with HTTP {}: {}",
                    model, ex.getStatusCode().value(), ex.getResponseBodyAsString());
            throw new EmbeddingUnavailableException(
                    "Ollama embedding service returned HTTP " + ex.getStatusCode().value(), ex);
        } catch (TransientAiException | NonTransientAiException ex) {
            log.warn("Ollama embedding request failed for model {}: {}", model, ex.getMessage());
            throw new EmbeddingUnavailableException(
                    "Ollama embedding service rejected the request: " + ex.getMessage(), ex);
        } catch (RestClientException ex) {
            log.warn("Ollama embedding request failed for model {}: {}", model, ex.getMessage());
            throw new EmbeddingUnavailableException(
                    "Ollama embedding service request failed", ex);
        } catch (RuntimeException ex) {
            log.warn("Unexpected embedding failure for model {}: {}", model, ex.getMessage(), ex);
            throw new EmbeddingUnavailableException(
                    "Embedding generation failed: " + safeMessage(ex), ex);
        }
    }

    private float[] extractVector(EmbeddingResponse response) {
        if (response == null || response.getResults() == null || response.getResults().isEmpty()) {
            throw new EmbeddingDimensionMismatchException(
                    "Embedding model '" + model + "' returned no vector; expected "
                            + expectedDimensions + " dimensions");
        }
        Embedding result = response.getResults().get(0);
        float[] vector = result == null ? null : result.getOutput();
        if (vector == null || vector.length == 0) {
            throw new EmbeddingDimensionMismatchException(
                    "Embedding model '" + model + "' returned no vector; expected "
                            + expectedDimensions + " dimensions");
        }
        return vector;
    }

    private void validateDimensions(float[] vector) {
        if (vector.length != expectedDimensions) {
            throw new EmbeddingDimensionMismatchException(
                    "Embedding model '" + model + "' returned " + vector.length
                            + " dimensions; expected " + expectedDimensions);
        }
        for (int i = 0; i < vector.length; i++) {
            if (!Float.isFinite(vector[i])) {
                throw new EmbeddingDimensionMismatchException(
                        "Embedding model '" + model + "' returned a non-finite value at index " + i);
            }
        }
    }

    private String safeMessage(Exception ex) {
        return ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
    }
}
