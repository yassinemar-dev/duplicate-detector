package com.smartdup.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Optional API-key protection for mutating endpoints.
 *
 * <p>When {@code api-key} is blank, mutating requests are allowed only when the
 * {@code local} Spring profile is active. This keeps local development convenient
 * without silently exposing non-local deployments.</p>
 */
@ConfigurationProperties(prefix = "app.security")
public record ApiSecurityProperties(String apiKey) {

    public boolean hasKey() {
        return apiKey != null && !apiKey.isBlank();
    }
}
