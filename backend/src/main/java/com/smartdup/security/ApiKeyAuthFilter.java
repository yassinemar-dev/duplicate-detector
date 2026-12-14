package com.smartdup.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartdup.config.ApiSecurityProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.time.OffsetDateTime;
import java.util.Set;

/**
 * Protects mutating API endpoints with a simple X-API-Key header.
 *
 * <p>Read endpoints remain public. When no API key is configured, mutating calls
 * are allowed only on the {@code local} profile; otherwise they are rejected.</p>
 */
@Component
public class ApiKeyAuthFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-API-Key";
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    private final ApiSecurityProperties properties;
    private final Environment environment;
    private final ObjectMapper objectMapper;

    public ApiKeyAuthFilter(ApiSecurityProperties properties,
                            Environment environment,
                            ObjectMapper objectMapper) {
        this.properties = properties;
        this.environment = environment;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (SAFE_METHODS.contains(request.getMethod())) {
            return true;
        }
        // Never block health/actuator/docs even if misconfigured as mutating.
        return path.equals("/api/health")
                || path.startsWith("/actuator")
                || path.startsWith("/swagger-ui")
                || path.startsWith("/v3/api-docs");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {
        if (isAllowed(request)) {
            filterChain.doFilter(request, response);
            return;
        }
        writeUnauthorized(request, response);
    }

    boolean isAllowed(HttpServletRequest request) {
        if (properties.hasKey()) {
            String provided = request.getHeader(HEADER);
            return provided != null && provided.equals(properties.apiKey());
        }
        return environment.matchesProfiles("local");
    }

    private void writeUnauthorized(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.UNAUTHORIZED,
                properties.hasKey()
                        ? "Missing or invalid X-API-Key header"
                        : "Mutating endpoints require X-API-Key when API_KEY is not configured "
                        + "outside the local profile");
        problem.setTitle("Unauthorized");
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("timestamp", OffsetDateTime.now().toString());
        problem.setProperty("path", request.getRequestURI());

        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), problem);
    }
}
