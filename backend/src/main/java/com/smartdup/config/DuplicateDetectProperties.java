package com.smartdup.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Guard for the controlled duplicate detection endpoint.
 *
 * <p>Default is {@code false}: PERSIST mode is refused until an operator
 * explicitly enables it for a controlled, synthetic-only run. This does not
 * authorize production persistence.</p>
 */
@ConfigurationProperties(prefix = "app.duplicates.detect")
public record DuplicateDetectProperties(boolean persistEnabled) {
}
