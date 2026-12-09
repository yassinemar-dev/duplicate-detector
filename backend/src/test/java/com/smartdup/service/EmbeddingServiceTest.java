package com.smartdup.service;

import com.smartdup.exception.BadRequestException;
import com.smartdup.exception.EmbeddingDimensionMismatchException;
import com.smartdup.exception.EmbeddingUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmbeddingServiceTest {

    private static final String MODEL = "nomic-embed-text";
    private static final int DIMENSIONS = 768;

    @Mock
    private EmbeddingModel embeddingModel;

    private EmbeddingService embeddingService;

    @BeforeEach
    void setUp() {
        embeddingService = new EmbeddingService(embeddingModel, MODEL, DIMENSIONS);
    }

    @Test
    void returnsVectorAndPinsConfiguredModel() {
        float[] vector = vector(DIMENSIONS, 0.25f);
        when(embeddingModel.call(any(EmbeddingRequest.class))).thenReturn(response(vector));

        float[] result = embeddingService.embed("name: lucie marie\ncity: paris");

        assertThat(result).hasSize(DIMENSIONS);
        ArgumentCaptor<EmbeddingRequest> captor = ArgumentCaptor.forClass(EmbeddingRequest.class);
        verify(embeddingModel).call(captor.capture());
        assertThat(captor.getValue().getOptions().getModel()).isEqualTo(MODEL);
        assertThat(captor.getValue().getInstructions()).containsExactly("name: lucie marie\ncity: paris");
    }

    @Test
    void rejectsWrongDimension() {
        when(embeddingModel.call(any(EmbeddingRequest.class))).thenReturn(response(vector(1024, 0.1f)));

        assertThatThrownBy(() -> embeddingService.embed("text"))
                .isInstanceOf(EmbeddingDimensionMismatchException.class)
                .hasMessageContaining("1024")
                .hasMessageContaining("768");
    }

    @Test
    void rejectsEmptyModelResponse() {
        when(embeddingModel.call(any(EmbeddingRequest.class)))
                .thenReturn(new EmbeddingResponse(List.of()));

        assertThatThrownBy(() -> embeddingService.embed("text"))
                .isInstanceOf(EmbeddingDimensionMismatchException.class)
                .hasMessageContaining("expected 768 dimensions");
    }

    @Test
    void rejectsNonFiniteValues() {
        float[] vector = vector(DIMENSIONS, 0.1f);
        vector[10] = Float.NaN;
        when(embeddingModel.call(any(EmbeddingRequest.class))).thenReturn(response(vector));

        assertThatThrownBy(() -> embeddingService.embed("text"))
                .isInstanceOf(EmbeddingDimensionMismatchException.class)
                .hasMessageContaining("non-finite");
    }

    @Test
    void mapsConnectionFailuresToUnavailable() {
        when(embeddingModel.call(any(EmbeddingRequest.class)))
                .thenThrow(new ResourceAccessException("Connection refused"));

        assertThatThrownBy(() -> embeddingService.embed("text"))
                .isInstanceOf(EmbeddingUnavailableException.class)
                .hasMessageContaining("connection error or timeout");
    }

    @Test
    void mapsHttpFailuresToUnavailable() {
        when(embeddingModel.call(any(EmbeddingRequest.class)))
                .thenThrow(new RestClientResponseException(
                        "model missing", 404, "Not Found", new HttpHeaders(), null, null));

        assertThatThrownBy(() -> embeddingService.embed("text"))
                .isInstanceOf(EmbeddingUnavailableException.class)
                .hasMessageContaining("HTTP 404");
    }

    @Test
    void rejectsBlankTextBeforeCallingModel() {
        assertThatThrownBy(() -> embeddingService.embed("   "))
                .isInstanceOf(BadRequestException.class);

        verify(embeddingModel, org.mockito.Mockito.never()).call(any(EmbeddingRequest.class));
    }

    private static EmbeddingResponse response(float[] vector) {
        return new EmbeddingResponse(List.of(new Embedding(vector, 0)));
    }

    private static float[] vector(int size, float value) {
        float[] vector = new float[size];
        java.util.Arrays.fill(vector, value);
        return vector;
    }
}
