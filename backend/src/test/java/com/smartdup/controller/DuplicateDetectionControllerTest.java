package com.smartdup.controller;

import com.smartdup.config.DuplicateDetectProperties;
import com.smartdup.dto.DuplicateDetectionPair;
import com.smartdup.dto.DuplicateDetectionResponse;
import com.smartdup.service.DuplicateDetectionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DuplicateDetectionController.class)
class DuplicateDetectionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DuplicateDetectionService duplicateDetectionService;

    @MockitoBean
    private DuplicateDetectProperties detectProperties;

    @Test
    void dryRunIsDefaultAndWritesNothing() throws Exception {
        DuplicateDetectionResponse response = new DuplicateDetectionResponse(
                "DRY_RUN", 950, 1200, 95, 0, 10, 2, 0.76,
                List.of(new DuplicateDetectionPair(6L, 924L, 0.8552)));
        when(duplicateDetectionService.dryRun(null, 0, 100)).thenReturn(response);

        mockMvc.perform(post("/api/duplicates/detect"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("DRY_RUN"))
                .andExpect(jsonPath("$.sourcesScanned").value(950))
                .andExpect(jsonPath("$.candidatesEvaluated").value(1200))
                .andExpect(jsonPath("$.qualifying").value(95))
                .andExpect(jsonPath("$.inserted").value(0))
                .andExpect(jsonPath("$.alreadyExisting").value(10))
                .andExpect(jsonPath("$.skippedNoEmbedding").value(2))
                .andExpect(jsonPath("$.thresholdUsed").value(0.76))
                .andExpect(jsonPath("$.sample[0].customerAId").value(6))
                .andExpect(jsonPath("$.sample[0].customerBId").value(924));

        verify(duplicateDetectionService).dryRun(null, 0, 100);
        verify(duplicateDetectionService, never()).persist(null, 0, 100);
    }

    @Test
    void dryRunAcceptsSingleCustomer() throws Exception {
        DuplicateDetectionResponse response = new DuplicateDetectionResponse(
                "DRY_RUN", 1, 5, 1, 0, 0, 0, 0.76,
                List.of(new DuplicateDetectionPair(1L, 801L, 0.93)));
        when(duplicateDetectionService.dryRun(1L, 0, 100)).thenReturn(response);

        mockMvc.perform(post("/api/duplicates/detect")
                        .param("mode", "DRY_RUN")
                        .param("customerId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sourcesScanned").value(1))
                .andExpect(jsonPath("$.qualifying").value(1));
    }

    @Test
    void persistIsRejectedWhenGuardDisabled() throws Exception {
        when(detectProperties.persistEnabled()).thenReturn(false);

        mockMvc.perform(post("/api/duplicates/detect").param("mode", "PERSIST"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("synthetic-only")))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("NOT production-authorized")))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("REQUIRES_EXTERNAL_VALIDATION")));

        verify(duplicateDetectionService, never()).persist(null, 0, 100);
    }

    @Test
    void persistRunsWhenGuardEnabled() throws Exception {
        when(detectProperties.persistEnabled()).thenReturn(true);
        DuplicateDetectionResponse response = new DuplicateDetectionResponse(
                "PERSIST", 950, 1200, 95, 95, 0, 0, 0.76, List.of());
        when(duplicateDetectionService.persist(null, 0, 100)).thenReturn(response);

        mockMvc.perform(post("/api/duplicates/detect").param("mode", "PERSIST"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("PERSIST"))
                .andExpect(jsonPath("$.inserted").value(95))
                .andExpect(jsonPath("$.alreadyExisting").value(0));

        verify(duplicateDetectionService).persist(null, 0, 100);
    }

    @Test
    void invalidModeReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/duplicates/detect").param("mode", "MAYBE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid request parameter"));
    }

    @Test
    void invalidCustomerIdReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/duplicates/detect").param("customerId", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"));
    }
}
