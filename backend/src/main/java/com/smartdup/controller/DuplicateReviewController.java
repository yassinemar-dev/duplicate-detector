package com.smartdup.controller;

import com.smartdup.dto.DuplicatePairDetailResponse;
import com.smartdup.dto.DuplicateReviewRequest;
import com.smartdup.dto.DuplicateReviewResponse;
import com.smartdup.dto.DuplicateReviewSubmissionResponse;
import com.smartdup.dto.PageResponse;
import com.smartdup.service.DuplicateReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/duplicates")
@Validated
@Tag(name = "Duplicate reviews", description = "Human-in-the-loop duplicate pair detail and review workflow")
public class DuplicateReviewController {

    private final DuplicateReviewService duplicateReviewService;

    public DuplicateReviewController(DuplicateReviewService duplicateReviewService) {
        this.duplicateReviewService = duplicateReviewService;
    }

    @GetMapping("/{id}")
    @Operation(
            summary = "Get duplicate pair detail",
            description = """
                    Returns one candidate pair with both sides resolved into full customer
                    records (or products for product pairs), plus similarity and status.
                    """)
    @ApiResponse(responseCode = "200", description = "Pair detail",
            content = @Content(examples = @ExampleObject(name = "pairDetail", value = """
                    {
                      "id": 1,
                      "type": "CUSTOMER",
                      "customerA": {
                        "id": 1,
                        "fullName": "Alexandrie Renault",
                        "email": "alexandrie.renault@example.fr",
                        "phone": "+33612345678",
                        "address": "12 rue de la Paix",
                        "city": "Paris",
                        "seedDuplicate": false,
                        "originalId": null,
                        "createdAt": "2026-11-03T14:00:00Z",
                        "updatedAt": "2026-11-03T14:00:00Z"
                      },
                      "customerB": {
                        "id": 801,
                        "fullName": "Alexandrie Renaubt",
                        "email": "alexandrie.renaubt@example.fr",
                        "phone": "0612345679",
                        "address": "12 rue de la Paix",
                        "city": "Paris",
                        "seedDuplicate": true,
                        "originalId": 1,
                        "createdAt": "2026-11-03T14:00:00Z",
                        "updatedAt": "2026-11-03T14:00:00Z"
                      },
                      "productA": null,
                      "productB": null,
                      "similarity": 0.93,
                      "status": "PENDING",
                      "createdAt": "2026-11-03T14:00:00Z",
                      "updatedAt": "2026-11-03T14:00:00Z"
                    }
                    """)))
    @ApiResponse(responseCode = "404", description = "Pair does not exist")
    public DuplicatePairDetailResponse get(
            @Parameter(description = "Duplicate pair id", example = "1")
            @PathVariable @Min(1) long id) {
        return duplicateReviewService.get(id);
    }

    @PostMapping("/{id}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "Submit a duplicate review",
            description = """
                    Appends one review history row and updates the pair status in the same
                    transaction. Re-review is allowed; earlier review rows are never deleted
                    or modified. Allowed decisions: CONFIRMED, REJECTED, SKIPPED.
                    """)
    @ApiResponse(responseCode = "201", description = "Review appended and pair status updated",
            content = @Content(examples = @ExampleObject(name = "reviewSubmitted", value = """
                    {
                      "pair": {
                        "id": 1,
                        "type": "CUSTOMER",
                        "customerA": { "id": 1, "fullName": "Alexandrie Renault" },
                        "customerB": { "id": 801, "fullName": "Alexandrie Renaubt" },
                        "productA": null,
                        "productB": null,
                        "similarity": 0.93,
                        "status": "CONFIRMED",
                        "createdAt": "2026-11-03T14:00:00Z",
                        "updatedAt": "2026-11-04T16:00:00Z"
                      },
                      "review": {
                        "id": 1,
                        "duplicatePairId": 1,
                        "reviewer": "alice@example.fr",
                        "decision": "CONFIRMED",
                        "comment": "Same person, different email",
                        "createdAt": "2026-11-04T16:00:00Z"
                      }
                    }
                    """)))
    @ApiResponse(responseCode = "400", description = "Invalid body, decision or reviewer/comment validation failure")
    @ApiResponse(responseCode = "404", description = "Pair does not exist")
    public DuplicateReviewSubmissionResponse submit(
            @Parameter(description = "Duplicate pair id", example = "1")
            @PathVariable @Min(1) long id,
            @Valid @RequestBody DuplicateReviewRequest request) {
        return duplicateReviewService.submit(id, request);
    }

    @GetMapping("/{id}/reviews")
    @Operation(
            summary = "List duplicate review history",
            description = """
                    Returns the append-only review history for one pair, newest first.
                    Allowed sort fields: id, createdAt, decision. Default: createdAt,desc.
                    """)
    @ApiResponse(responseCode = "200", description = "Review history page")
    @ApiResponse(responseCode = "400", description = "Invalid pagination or sort parameter")
    @ApiResponse(responseCode = "404", description = "Pair does not exist")
    public PageResponse<DuplicateReviewResponse> reviews(
            @Parameter(description = "Duplicate pair id", example = "1")
            @PathVariable @Min(1) long id,
            @Parameter(description = "Zero-based page index", example = "0")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Page size, 1-100", example = "20")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @Parameter(description = "Sort expression, for example createdAt,desc",
                    example = "createdAt,desc")
            @RequestParam(required = false) String sort) {
        return duplicateReviewService.listReviews(id, page, size, sort);
    }
}
