package com.smartdup.controller;

import com.smartdup.dto.CustomerEmbeddingResponse;
import com.smartdup.dto.EmbeddingBatchResponse;
import com.smartdup.dto.EmbeddingGenerationStatus;
import com.smartdup.dto.EmbeddingStatsResponse;
import com.smartdup.exception.EmbeddingDimensionMismatchException;
import com.smartdup.exception.EmbeddingUnavailableException;
import com.smartdup.exception.ResourceNotFoundException;
import com.smartdup.service.EmbeddingBatchService;
import com.smartdup.service.EmbeddingGenerationService;
import com.smartdup.service.EmbeddingStatsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(EmbeddingController.class)
class EmbeddingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EmbeddingGenerationService generationService;

    @MockitoBean
    private EmbeddingBatchService batchService;

    @MockitoBean
    private EmbeddingStatsService statsService;

    @Test
    void generatesOneCustomerEmbedding() throws Exception {
        when(generationService.generateForCustomer(1L)).thenReturn(response(1L, EmbeddingGenerationStatus.GENERATED));

        mockMvc.perform(post("/api/embeddings/customers/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerId").value(1))
                .andExpect(jsonPath("$.model").value("nomic-embed-text"))
                .andExpect(jsonPath("$.dimensions").value(768))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.status").value("GENERATED"));
    }

    @Test
    void returnsProblemDetailWhenCustomerIsMissing() throws Exception {
        when(generationService.generateForCustomer(999L))
                .thenThrow(new ResourceNotFoundException("Customer 999 was not found"));

        mockMvc.perform(post("/api/embeddings/customers/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource not found"));
    }

    @Test
    void returnsServiceUnavailableWhenOllamaIsDown() throws Exception {
        when(generationService.generateForCustomer(1L))
                .thenThrow(new EmbeddingUnavailableException("Ollama embedding service is unavailable"));

        mockMvc.perform(post("/api/embeddings/customers/1"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.title").value("Embedding service unavailable"));
    }

    @Test
    void returnsBadGatewayOnDimensionMismatch() throws Exception {
        when(generationService.generateForCustomer(1L))
                .thenThrow(new EmbeddingDimensionMismatchException("returned 1024 dimensions; expected 768"));

        mockMvc.perform(post("/api/embeddings/customers/1"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.title").value("Invalid embedding response"));
    }

    @Test
    void returnsBatchSummary() throws Exception {
        when(batchService.generateAll(10, 2)).thenReturn(new EmbeddingBatchResponse(
                10, 950, 2, 2, 1, 1, 0, 0, 15,
                List.of()));

        mockMvc.perform(post("/api/embeddings/customers/generate-all")
                        .param("batchSize", "10")
                        .param("maxCustomers", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.batchSize").value(10))
                .andExpect(jsonPath("$.processedCustomers").value(2))
                .andExpect(jsonPath("$.generated").value(1))
                .andExpect(jsonPath("$.skipped").value(1))
                .andExpect(jsonPath("$.failures").isEmpty());
    }

    @Test
    void rejectsInvalidBatchSize() throws Exception {
        mockMvc.perform(post("/api/embeddings/customers/generate-all")
                        .param("batchSize", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"));
    }

    @Test
    void returnsStats() throws Exception {
        when(statsService.stats()).thenReturn(new EmbeddingStatsResponse(
                "nomic-embed-text", 768, 950, 1, 949, 1, 1, 0));

        mockMvc.perform(get("/api/embeddings/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.model").value("nomic-embed-text"))
                .andExpect(jsonPath("$.dimensions").value(768))
                .andExpect(jsonPath("$.totalCustomers").value(950))
                .andExpect(jsonPath("$.customersWithActiveEmbedding").value(1))
                .andExpect(jsonPath("$.customersWithoutActiveEmbedding").value(949));
    }

    private static CustomerEmbeddingResponse response(long customerId,
                                                      EmbeddingGenerationStatus status) {
        return new CustomerEmbeddingResponse(
                1L,
                customerId,
                "nomic-embed-text",
                768,
                "a".repeat(64),
                1L,
                true,
                status,
                OffsetDateTime.parse("2026-11-04T16:00:00Z"));
    }
}
