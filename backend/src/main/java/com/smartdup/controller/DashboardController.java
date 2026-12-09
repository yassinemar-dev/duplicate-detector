package com.smartdup.controller;

import com.smartdup.dto.DashboardStatsResponse;
import com.smartdup.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
@Tag(name = "Dashboard", description = "Aggregate counters for the review dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/stats")
    @Operation(
            summary = "Dashboard statistics",
            description = """
                    Returns customer, product, embedding, duplicate-pair and review counters.
                    The values come from live aggregate queries, not cached data.
                    """)
    @ApiResponse(responseCode = "200", description = "Dashboard counters",
            content = @Content(examples = @ExampleObject(name = "stats", value = """
                    {
                      "totalCustomers": 950,
                      "seedDuplicates": 150,
                      "originalCustomers": 800,
                      "totalProducts": 0,
                      "activeProducts": 0,
                      "totalEmbeddings": 0,
                      "activeEmbeddings": 0,
                      "totalDuplicatePairs": 0,
                      "pendingDuplicatePairs": 0,
                      "confirmedDuplicatePairs": 0,
                      "rejectedDuplicatePairs": 0,
                      "skippedDuplicatePairs": 0,
                      "totalReviews": 0,
                      "averageSimilarity": null
                    }
                    """)))
    public DashboardStatsResponse stats() {
        return dashboardService.stats();
    }
}
