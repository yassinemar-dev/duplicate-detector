package com.smartdup.controller;

import com.smartdup.dto.HealthResponse;
import com.smartdup.service.HealthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/health")
@Tag(name = "Health", description = "Application and database health")
public class HealthController {

    private final HealthService healthService;

    public HealthController(HealthService healthService) {
        this.healthService = healthService;
    }

    @GetMapping
    @Operation(
            summary = "Check application health",
            description = """
                    Verifies PostgreSQL connectivity and reports the latest successful Flyway
                    migration version. Mirrors the essential information from /actuator/health
                    in a compact, API-stable shape.
                    """)
    @ApiResponse(responseCode = "200", description = "Application and database are up",
            content = @Content(examples = @ExampleObject(name = "healthy", value = """
                    {
                      "status": "UP",
                      "application": "smartdup-backend",
                      "version": "0.1.0",
                      "database": "UP",
                      "flywayVersion": "5",
                      "timestamp": "2026-11-04T09:15:00Z"
                    }
                    """)))
    @ApiResponse(responseCode = "503", description = "Database is unavailable")
    public ResponseEntity<HealthResponse> health() {
        HealthResponse response = healthService.check();
        HttpStatus status = "UP".equals(response.status()) ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;
        return ResponseEntity.status(status).body(response);
    }
}
