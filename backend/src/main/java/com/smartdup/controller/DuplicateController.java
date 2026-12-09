package com.smartdup.controller;

import com.smartdup.dto.CandidateSearchResponse;
import com.smartdup.dto.DuplicatePairResponse;
import com.smartdup.dto.PageResponse;
import com.smartdup.entity.DuplicateStatus;
import com.smartdup.service.CandidateRetrievalService;
import com.smartdup.service.DuplicateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/duplicates")
@Validated
@Tag(name = "Duplicate pairs", description = "Duplicate candidates and candidate pairs produced by the matching pipeline")
public class DuplicateController {

    private final DuplicateService duplicateService;
    private final CandidateRetrievalService candidateRetrievalService;

    public DuplicateController(DuplicateService duplicateService,
                               CandidateRetrievalService candidateRetrievalService) {
        this.duplicateService = duplicateService;
        this.candidateRetrievalService = candidateRetrievalService;
    }

    @GetMapping
    @Operation(
            summary = "List duplicate pairs",
            description = """
                    Returns paginated candidate pairs. Both sides are resolved into compact
                    customer or product summaries. Optionally filter by review status.
                    Allowed sort fields: id, similarity, status, createdAt, updatedAt.
                    """)
    @ApiResponse(responseCode = "200", description = "Duplicate pairs page",
            content = @Content(examples = @ExampleObject(name = "duplicatePage", value = """
                    {
                      "content": [
                        {
                          "id": 1,
                          "type": "CUSTOMER",
                          "customerA": {
                            "id": 1,
                            "fullName": "Alexandrie Renault",
                            "email": "alexandrie.renault@example.fr",
                            "phone": "+33612345678",
                            "city": "Paris",
                            "seedDuplicate": false,
                            "originalId": null
                          },
                          "customerB": {
                            "id": 801,
                            "fullName": "Alexandrie Renaubt",
                            "email": "alexandrie.renaubt@example.fr",
                            "phone": "0612345679",
                            "city": "Paris",
                            "seedDuplicate": true,
                            "originalId": 1
                          },
                          "productA": null,
                          "productB": null,
                          "similarity": 0.93,
                          "status": "PENDING",
                          "createdAt": "2026-11-03T14:00:00Z",
                          "updatedAt": "2026-11-03T14:00:00Z"
                        }
                      ],
                      "page": 0,
                      "size": 20,
                      "totalElements": 1,
                      "totalPages": 1,
                      "first": true,
                      "last": true,
                      "sort": "createdAt: DESC"
                    }
                    """)))
    @ApiResponse(responseCode = "400", description = "Invalid status, pagination or sort parameter")
    public PageResponse<DuplicatePairResponse> list(
            @Parameter(description = "Optional review status filter", example = "PENDING")
            @RequestParam(required = false) DuplicateStatus status,
            @Parameter(description = "Zero-based page index", example = "0")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Page size, 1-100", example = "20")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @Parameter(description = "Sort expression, for example similarity,desc",
                    example = "createdAt,desc")
            @RequestParam(required = false) String sort) {
        return duplicateService.list(status, page, size, sort);
    }

    @GetMapping("/candidates/{customerId}")
    @Operation(
            summary = "Find and score candidate duplicate customers",
            description = """
                    Compares the source customer's active embedding with every other active
                    customer embedding of the same model using pgvector cosine distance, then
                    combines embedding similarity with deterministic name, email, phone and
                    address signals into a hybrid duplicate score.
                    `minSimilarity` filters on embedding similarity; results are ordered by
                    descending hybrid score. This endpoint only reads stored data, never calls
                    Ollama and never persists duplicate pairs.
                    """)
    @ApiResponse(responseCode = "200", description = "Scored candidates ordered by hybrid score",
            content = @Content(
                    schema = @Schema(implementation = CandidateSearchResponse.class),
                    examples = @ExampleObject(name = "candidateSearch", value = """
                    {
                      "sourceCustomerId": 1,
                      "model": "nomic-embed-text",
                      "results": [
                        {
                          "customerId": 802,
                          "embeddingModel": "nomic-embed-text",
                          "cosineDistance": 0.07,
                          "embeddingSimilarity": 0.93,
                          "nameSimilarity": 0.96,
                          "emailSimilarity": 1.0,
                          "phoneSimilarity": 1.0,
                          "addressSimilarity": 0.82,
                          "hybridScore": 0.934,
                          "confidence": "HIGH"
                        }
                      ],
                      "totalCandidates": 1
                    }
                    """)))
    @ApiResponse(responseCode = "400", description = "Invalid topK or minSimilarity")
    @ApiResponse(responseCode = "404", description = "Customer or active embedding not found")
    public CandidateSearchResponse findCandidates(
            @Parameter(description = "Source customer identifier", example = "1")
            @PathVariable long customerId,
            @Parameter(description = "Maximum number of candidates, 1-50", example = "10")
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int topK,
            @Parameter(description = "Minimum cosine similarity, 0.0-1.0", example = "0.50")
            @RequestParam(defaultValue = "0.50")
            @DecimalMin("0.0") @DecimalMax("1.0") double minSimilarity) {
        return candidateRetrievalService.findCandidates(customerId, topK, minSimilarity);
    }
}
