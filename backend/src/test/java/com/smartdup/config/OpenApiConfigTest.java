package com.smartdup.config;

import io.swagger.v3.oas.models.OpenAPI;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OpenApiConfigTest {

    @Test
    void describesTheImplementedReviewAndDetectionSurface() {
        OpenAPI openAPI = new OpenApiConfig().smartDupOpenAPI();

        String description = openAPI.getInfo().getDescription();
        assertThat(description)
                .contains("review")
                .contains("controlled detection")
                .contains("synthetic-only")
                .doesNotContain("review actions are not");
        assertThat(openAPI.getInfo().getTitle()).isEqualTo("Smart Duplicate Detection API");
    }
}
