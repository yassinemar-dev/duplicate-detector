package com.smartdup.controller;

import com.smartdup.dto.CandidateCustomerResponse;
import com.smartdup.dto.CandidateSearchResponse;
import com.smartdup.dto.DuplicateConfidence;
import com.smartdup.dto.DuplicatePairResponse;
import com.smartdup.dto.PageResponse;
import com.smartdup.entity.DuplicateStatus;
import com.smartdup.exception.ResourceNotFoundException;
import com.smartdup.service.CandidateRetrievalService;
import com.smartdup.service.DuplicateService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DuplicateController.class)
class DuplicateControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DuplicateService duplicateService;

    @MockitoBean
    private CandidateRetrievalService candidateRetrievalService;

    @Test
    void listFiltersByStatusAndReturnsPairs() throws Exception {
        DuplicatePairResponse pair = new DuplicatePairResponse(
                1L, "CUSTOMER", null, null, null, null, 0.93, DuplicateStatus.PENDING,
                OffsetDateTime.parse("2026-11-03T14:00:00Z"),
                OffsetDateTime.parse("2026-11-03T14:00:00Z"));
        PageResponse<DuplicatePairResponse> page = new PageResponse<>(
                List.of(pair), 0, 20, 1, 1, true, true, "createdAt: DESC");
        when(duplicateService.list(DuplicateStatus.PENDING, 0, 20, null)).thenReturn(page);

        mockMvc.perform(get("/api/duplicates").param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].status").value("PENDING"))
                .andExpect(jsonPath("$.content[0].similarity").value(0.93));
    }

    @Test
    void listRejectsUnknownStatus() throws Exception {
        mockMvc.perform(get("/api/duplicates").param("status", "NOT_A_STATUS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid request parameter"));
    }

    @Test
    void listRejectsUnsupportedSortField() throws Exception {
        when(duplicateService.list(null, 0, 20, "foo,asc"))
                .thenThrow(new com.smartdup.exception.BadRequestException("Unsupported sort field: foo"));

        mockMvc.perform(get("/api/duplicates").param("sort", "foo,asc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid request"));
    }

    @Test
    void candidatesReturnsSearchResponse() throws Exception {
        CandidateSearchResponse response = new CandidateSearchResponse(
                1L, "nomic-embed-text",
                List.of(new CandidateCustomerResponse(
                        802L, "nomic-embed-text", 0.07, 0.93,
                        0.96, 1.0, 1.0, 0.82, 0.934, DuplicateConfidence.HIGH)),
                1);
        when(candidateRetrievalService.findCandidates(1L, 10, 0.5)).thenReturn(response);

        mockMvc.perform(get("/api/duplicates/candidates/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sourceCustomerId").value(1))
                .andExpect(jsonPath("$.model").value("nomic-embed-text"))
                .andExpect(jsonPath("$.totalCandidates").value(1))
                .andExpect(jsonPath("$.results[0].customerId").value(802))
                .andExpect(jsonPath("$.results[0].embeddingModel").value("nomic-embed-text"))
                .andExpect(jsonPath("$.results[0].cosineDistance").value(0.07))
                .andExpect(jsonPath("$.results[0].embeddingSimilarity").value(0.93))
                .andExpect(jsonPath("$.results[0].nameSimilarity").value(0.96))
                .andExpect(jsonPath("$.results[0].emailSimilarity").value(1.0))
                .andExpect(jsonPath("$.results[0].phoneSimilarity").value(1.0))
                .andExpect(jsonPath("$.results[0].addressSimilarity").value(0.82))
                .andExpect(jsonPath("$.results[0].hybridScore").value(0.934))
                .andExpect(jsonPath("$.results[0].confidence").value("HIGH"));
    }

    @Test
    void candidatesPassesQueryParameters() throws Exception {
        CandidateSearchResponse response = new CandidateSearchResponse(
                1L, "nomic-embed-text", List.of(), 0);
        when(candidateRetrievalService.findCandidates(1L, 5, 0.75)).thenReturn(response);

        mockMvc.perform(get("/api/duplicates/candidates/1")
                        .param("topK", "5")
                        .param("minSimilarity", "0.75"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isEmpty());
    }

    @Test
    void candidatesRejectsTopKAboveMaximum() throws Exception {
        mockMvc.perform(get("/api/duplicates/candidates/1").param("topK", "51"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"));
    }

    @Test
    void candidatesRejectsTopKBelowMinimum() throws Exception {
        mockMvc.perform(get("/api/duplicates/candidates/1").param("topK", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"));
    }

    @Test
    void candidatesRejectsMinSimilarityOutsideRange() throws Exception {
        mockMvc.perform(get("/api/duplicates/candidates/1").param("minSimilarity", "1.5"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"));
    }

    @Test
    void candidatesReturnsNotFoundForMissingCustomer() throws Exception {
        when(candidateRetrievalService.findCandidates(999L, 10, 0.5))
                .thenThrow(new ResourceNotFoundException("Customer 999 was not found"));

        mockMvc.perform(get("/api/duplicates/candidates/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource not found"))
                .andExpect(jsonPath("$.detail").value("Customer 999 was not found"));
    }
}
