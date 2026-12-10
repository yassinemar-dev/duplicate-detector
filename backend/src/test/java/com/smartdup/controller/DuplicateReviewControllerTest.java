package com.smartdup.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartdup.dto.CustomerResponse;
import com.smartdup.dto.DuplicatePairDetailResponse;
import com.smartdup.dto.DuplicateReviewRequest;
import com.smartdup.dto.DuplicateReviewResponse;
import com.smartdup.dto.DuplicateReviewSubmissionResponse;
import com.smartdup.dto.PageResponse;
import com.smartdup.entity.DuplicateStatus;
import com.smartdup.entity.ReviewDecision;
import com.smartdup.exception.BadRequestException;
import com.smartdup.exception.ResourceNotFoundException;
import com.smartdup.service.DuplicateReviewService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DuplicateReviewController.class)
class DuplicateReviewControllerTest {

    private static final OffsetDateTime CREATED =
            OffsetDateTime.parse("2026-11-03T14:00:00Z");
    private static final OffsetDateTime REVIEWED =
            OffsetDateTime.parse("2026-11-04T16:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private DuplicateReviewService duplicateReviewService;

    @Test
    void getReturnsPairDetailWithBothCustomers() throws Exception {
        CustomerResponse customerA = customer(1L, "Alexandrie Renault", false, null);
        CustomerResponse customerB = customer(801L, "Alexandrie Renaubt", true, 1L);
        DuplicatePairDetailResponse detail = new DuplicatePairDetailResponse(
                1L, "CUSTOMER", customerA, customerB, null, null,
                0.93, DuplicateStatus.PENDING, CREATED, CREATED);
        when(duplicateReviewService.get(1L)).thenReturn(detail);

        mockMvc.perform(get("/api/duplicates/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.type").value("CUSTOMER"))
                .andExpect(jsonPath("$.customerA.id").value(1))
                .andExpect(jsonPath("$.customerA.fullName").value("Alexandrie Renault"))
                .andExpect(jsonPath("$.customerA.address").value("12 rue de la Paix"))
                .andExpect(jsonPath("$.customerB.id").value(801))
                .andExpect(jsonPath("$.customerB.seedDuplicate").value(true))
                .andExpect(jsonPath("$.similarity").value(0.93))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void getReturnsNotFoundForMissingPair() throws Exception {
        when(duplicateReviewService.get(999L))
                .thenThrow(new ResourceNotFoundException("Duplicate pair 999 was not found"));

        mockMvc.perform(get("/api/duplicates/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource not found"))
                .andExpect(jsonPath("$.detail").value("Duplicate pair 999 was not found"));
    }

    @Test
    void getRejectsNonPositiveIdentifier() throws Exception {
        mockMvc.perform(get("/api/duplicates/0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"));
    }

    @Test
    void submitAppendsReviewAndReturnsUpdatedPair() throws Exception {
        DuplicatePairDetailResponse updatedPair = new DuplicatePairDetailResponse(
                1L, "CUSTOMER", customer(1L, "Alexandrie Renault", false, null),
                customer(801L, "Alexandrie Renaubt", true, 1L), null, null,
                0.93, DuplicateStatus.CONFIRMED, CREATED, REVIEWED);
        DuplicateReviewResponse review = new DuplicateReviewResponse(
                7L, 1L, "alice@example.fr", ReviewDecision.CONFIRMED,
                "Same person, different email", REVIEWED);
        when(duplicateReviewService.submit(eq(1L), any(DuplicateReviewRequest.class)))
                .thenReturn(new DuplicateReviewSubmissionResponse(updatedPair, review));

        DuplicateReviewRequest request = new DuplicateReviewRequest(
                ReviewDecision.CONFIRMED, "alice@example.fr", "Same person, different email");

        mockMvc.perform(post("/api/duplicates/1/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.pair.id").value(1))
                .andExpect(jsonPath("$.pair.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.review.id").value(7))
                .andExpect(jsonPath("$.review.duplicatePairId").value(1))
                .andExpect(jsonPath("$.review.reviewer").value("alice@example.fr"))
                .andExpect(jsonPath("$.review.decision").value("CONFIRMED"))
                .andExpect(jsonPath("$.review.comment").value("Same person, different email"));
    }

    @Test
    void submitRejectsMissingReviewer() throws Exception {
        DuplicateReviewRequest request = new DuplicateReviewRequest(
                ReviewDecision.CONFIRMED, "   ", null);

        mockMvc.perform(post("/api/duplicates/1/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors.reviewer").value("reviewer is required"));
    }

    @Test
    void submitRejectsReviewerLongerThanSchemaLimit() throws Exception {
        DuplicateReviewRequest request = new DuplicateReviewRequest(
                ReviewDecision.REJECTED, "x".repeat(121), null);

        mockMvc.perform(post("/api/duplicates/1/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors.reviewer")
                        .value("reviewer must be at most 120 characters"));
    }

    @Test
    void submitRejectsUnknownDecision() throws Exception {
        mockMvc.perform(post("/api/duplicates/1/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"MAYBE\",\"reviewer\":\"alice@example.fr\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Malformed request body"));
    }

    @Test
    void submitReturnsNotFoundForMissingPair() throws Exception {
        when(duplicateReviewService.submit(eq(999L), any(DuplicateReviewRequest.class)))
                .thenThrow(new ResourceNotFoundException("Duplicate pair 999 was not found"));

        DuplicateReviewRequest request = new DuplicateReviewRequest(
                ReviewDecision.CONFIRMED, "alice@example.fr", null);

        mockMvc.perform(post("/api/duplicates/999/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource not found"))
                .andExpect(jsonPath("$.detail").value("Duplicate pair 999 was not found"));
    }

    @Test
    void reviewsReturnsHistoryNewestFirst() throws Exception {
        DuplicateReviewResponse newest = new DuplicateReviewResponse(
                9L, 1L, "bob@example.fr", ReviewDecision.REJECTED,
                "Different people", OffsetDateTime.parse("2026-11-05T09:00:00Z"));
        DuplicateReviewResponse older = new DuplicateReviewResponse(
                8L, 1L, "alice@example.fr", ReviewDecision.SKIPPED,
                null, REVIEWED);
        PageResponse<DuplicateReviewResponse> page = new PageResponse<>(
                List.of(newest, older), 0, 20, 2, 1, true, true, "createdAt: DESC");
        when(duplicateReviewService.listReviews(1L, 0, 20, null)).thenReturn(page);

        mockMvc.perform(get("/api/duplicates/1/reviews"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(9))
                .andExpect(jsonPath("$.content[0].decision").value("REJECTED"))
                .andExpect(jsonPath("$.content[1].id").value(8))
                .andExpect(jsonPath("$.content[1].decision").value("SKIPPED"))
                .andExpect(jsonPath("$.sort").value("createdAt: DESC"));
    }

    @Test
    void reviewsReturnsNotFoundForMissingPair() throws Exception {
        when(duplicateReviewService.listReviews(999L, 0, 20, null))
                .thenThrow(new ResourceNotFoundException("Duplicate pair 999 was not found"));

        mockMvc.perform(get("/api/duplicates/999/reviews"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource not found"));
    }

    @Test
    void reviewsRejectsUnsupportedSortField() throws Exception {
        when(duplicateReviewService.listReviews(1L, 0, 20, "foo,asc"))
                .thenThrow(new BadRequestException("Unsupported sort field: foo"));

        mockMvc.perform(get("/api/duplicates/1/reviews").param("sort", "foo,asc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid request"));
    }

    private static CustomerResponse customer(long id,
                                             String fullName,
                                             boolean seedDuplicate,
                                             Long originalId) {
        return new CustomerResponse(
                id,
                fullName,
                fullName.toLowerCase().replace(' ', '.') + "@example.fr",
                "+33612345678",
                "12 rue de la Paix",
                "Paris",
                seedDuplicate,
                originalId,
                CREATED,
                CREATED);
    }
}
