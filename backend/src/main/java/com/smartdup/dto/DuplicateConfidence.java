package com.smartdup.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Confidence band derived from the hybrid duplicate score. The thresholds are
 * configurable engineering defaults, not statistically validated cut-offs.
 */
@Schema(description = "Confidence band derived from the hybrid duplicate score")
public enum DuplicateConfidence {

    @Schema(description = "Hybrid score is at or above the configured high threshold")
    HIGH,

    @Schema(description = "Hybrid score is at or above the configured medium threshold")
    MEDIUM,

    @Schema(description = "Hybrid score is below the configured medium threshold")
    LOW
}
