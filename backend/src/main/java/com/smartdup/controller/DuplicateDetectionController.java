package com.smartdup.controller;

import com.smartdup.config.DuplicateDetectProperties;
import com.smartdup.dto.DuplicateDetectionResponse;
import com.smartdup.exception.ConflictException;
import com.smartdup.service.DuplicateDetectionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/duplicates")
@Validated
@Tag(name = "Duplicate detection", description = "Controlled duplicate detection (dry-run / persist)")
public class DuplicateDetectionController {

    static final String PERSIST_DISABLED_MESSAGE =
            "PERSIST mode is disabled (app.duplicates.detect.persist-enabled=false). "
                    + "Dry-run is available. Persistence is limited to synthetic-only "
                    + "validated data (decision threshold 0.76, TP 95 / FP 0 / FN 55) and is "
                    + "NOT production-authorized; REQUIRES_EXTERNAL_VALIDATION.";

    private final DuplicateDetectionService duplicateDetectionService;
    private final DuplicateDetectProperties detectProperties;

    public DuplicateDetectionController(DuplicateDetectionService duplicateDetectionService,
                                        DuplicateDetectProperties detectProperties) {
        this.duplicateDetectionService = duplicateDetectionService;
        this.detectProperties = detectProperties;
    }

    @PostMapping("/detect")
    @Operation(
            summary = "Run controlled duplicate detection",
            description = """
                    DRY_RUN (default) evaluates qualifying pairs and returns counts only.
                    PERSIST inserts new qualifying canonical pairs as PENDING. PERSIST is
                    guarded by app.duplicates.detect.persist-enabled and is refused by default.
                    Sources without an active embedding are counted and skipped.
                    """)
    public DuplicateDetectionResponse detect(
            @Parameter(description = "Execution mode", example = "DRY_RUN")
            @RequestParam(defaultValue = "DRY_RUN") DetectionMode mode,
            @Parameter(description = "Optional single source customer id; omit to scan a page of customers")
            @RequestParam(required = false) @Min(1) Long customerId,
            @Parameter(description = "Zero-based page index when scanning all customers", example = "0")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Page size when scanning all customers, 1-200", example = "100")
            @RequestParam(defaultValue = "100") @Min(1) @Max(200) int size) {
        if (mode == DetectionMode.PERSIST && !detectProperties.persistEnabled()) {
            throw new ConflictException(PERSIST_DISABLED_MESSAGE);
        }
        return mode == DetectionMode.PERSIST
                ? duplicateDetectionService.persist(customerId, page, size)
                : duplicateDetectionService.dryRun(customerId, page, size);
    }

    public enum DetectionMode {
        DRY_RUN,
        PERSIST
    }
}
