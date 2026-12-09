package com.smartdup.service;

import com.smartdup.dto.HealthResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;

@Service
public class HealthService {

    private static final Logger log = LoggerFactory.getLogger(HealthService.class);

    private final JdbcTemplate jdbcTemplate;
    private final String applicationName;
    private final String applicationVersion;

    public HealthService(JdbcTemplate jdbcTemplate,
                         @Value("${spring.application.name}") String applicationName,
                         @Value("${app.version:0.1.0}") String applicationVersion) {
        this.jdbcTemplate = jdbcTemplate;
        this.applicationName = applicationName;
        this.applicationVersion = applicationVersion;
    }

    public HealthResponse check() {
        try {
            jdbcTemplate.queryForObject("SELECT 1", Integer.class);
        } catch (DataAccessException ex) {
            log.error("Database health check failed: {}", ex.getMessage());
            return new HealthResponse(
                    "DOWN",
                    applicationName,
                    applicationVersion,
                    "DOWN",
                    "unknown",
                    OffsetDateTime.now());
        }

        String flywayVersion = "unknown";
        try {
            String version = jdbcTemplate.queryForObject(
                    "SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank DESC LIMIT 1",
                    String.class);
            if (version != null) {
                flywayVersion = version;
            }
        } catch (DataAccessException ex) {
            log.warn("Could not read Flyway history: {}", ex.getMessage());
        }

        return new HealthResponse(
                "UP",
                applicationName,
                applicationVersion,
                "UP",
                flywayVersion,
                OffsetDateTime.now());
    }
}
