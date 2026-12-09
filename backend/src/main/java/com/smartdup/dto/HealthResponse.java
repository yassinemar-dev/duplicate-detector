package com.smartdup.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "Application and database health")
public record HealthResponse(
        @Schema(description = "Overall status", example = "UP", allowableValues = {"UP", "DOWN"}) String status,
        @Schema(description = "Application name", example = "smartdup-backend") String application,
        @Schema(description = "Application version", example = "0.1.0") String version,
        @Schema(description = "PostgreSQL connectivity", example = "UP") String database,
        @Schema(description = "Latest successful Flyway version", example = "5") String flywayVersion,
        @Schema(description = "Check timestamp (UTC)", example = "2026-11-04T09:15:00Z") OffsetDateTime timestamp) {
}
