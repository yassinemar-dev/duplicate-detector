package com.smartdup.controller;

import com.smartdup.dto.CustomerEmbeddingResponse;
import com.smartdup.dto.EmbeddingBatchResponse;
import com.smartdup.dto.EmbeddingStatsResponse;
import com.smartdup.service.EmbeddingBatchService;
import com.smartdup.service.EmbeddingGenerationService;
import com.smartdup.service.EmbeddingStatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/embeddings")
@Validated
@Tag(name = "Embeddings", description = "Generate and inspect customer embeddings")
public class EmbeddingController {

    private final EmbeddingGenerationService generationService;
    private final EmbeddingBatchService batchService;
    private final EmbeddingStatsService statsService;

    public EmbeddingController(EmbeddingGenerationService generationService,
                               EmbeddingBatchService batchService,
                               EmbeddingStatsService statsService) {
        this.generationService = generationService;
        this.batchService = batchService;
        this.statsService = statsService;
    }

    @PostMapping("/customers/{id}")
    @Operation(
            summary = "Generate an embedding for one customer",
            description = """
                    Builds the canonical customer text, hashes it, and stores a vector.
                    If the active vector already has the same hash the call is a no-op.
                    A newer vector deactivates the previous row but never deletes it.
                    """)
    @ApiResponse(responseCode = "200", description = "Embedding generated, reused or skipped",
            content = @Content(examples = @ExampleObject(name = "generated", value = """
                    {
                      "id": 1,
                      "customerId": 1,
                      "model": "nomic-embed-text",
                      "dimensions": 768,
                      "contentHash": "0f4c...64 hex characters...",
                      "entityVersion": 1,
                      "active": true,
                      "status": "GENERATED",
                      "createdAt": "2026-11-04T16:00:00Z"
                    }
                    """)))
    @ApiResponse(responseCode = "404", description = "Customer does not exist")
    @ApiResponse(responseCode = "502", description = "Embedding model returned an invalid vector")
    @ApiResponse(responseCode = "503", description = "Ollama is unavailable or timed out")
    public CustomerEmbeddingResponse generate(
            @Parameter(description = "Customer id", example = "1")
            @PathVariable @Min(1) long id) {
        return generationService.generateForCustomer(id);
    }

    @PostMapping("/customers/generate-all")
    @Operation(
            summary = "Generate embeddings for a batch of customers",
            description = """
                    Pages through customers in configurable batches. Each customer is
                    committed independently, unchanged content is skipped, and failures are
                    returned instead of being dropped. Re-running is safe.
                    """)
    @ApiResponse(responseCode = "200", description = "Batch summary and per-customer failures")
    public EmbeddingBatchResponse generateAll(
            @Parameter(description = "Batch/page size (1-500); defaults to app.embedding.batch-size", example = "25")
            @RequestParam(required = false) @Min(1) @Max(500) Integer batchSize,
            @Parameter(description = "Optional cap on customers processed in this run", example = "10")
            @RequestParam(required = false) @Min(1) Integer maxCustomers) {
        return batchService.generateAll(batchSize, maxCustomers);
    }

    @GetMapping("/stats")
    @Operation(
            summary = "Embedding pipeline statistics",
            description = "Counts active, superseded and missing customer embeddings for the configured model.")
    @ApiResponse(responseCode = "200", description = "Live embedding counters",
            content = @Content(examples = @ExampleObject(name = "stats", value = """
                    {
                      "model": "nomic-embed-text",
                      "dimensions": 768,
                      "totalCustomers": 950,
                      "customersWithActiveEmbedding": 1,
                      "customersWithoutActiveEmbedding": 949,
                      "totalEmbeddings": 1,
                      "activeEmbeddings": 1,
                      "inactiveEmbeddings": 0
                    }
                    """)))
    public EmbeddingStatsResponse stats() {
        return statsService.stats();
    }
}
