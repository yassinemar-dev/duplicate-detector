package com.smartdup.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartdup.config.ApiSecurityProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ApiKeyAuthFilterTest {

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @Test
    void mutatingRequestIsRejectedWithoutKeyWhenNoKeyConfiguredAndNotLocal() throws Exception {
        MockMvc mockMvc = build(new ApiSecurityProperties(""), new MockEnvironment());

        mockMvc.perform(post("/api/duplicates/detect"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("X-API-Key")));
    }

    @Test
    void mutatingRequestIsAllowedWithoutKeyOnLocalProfile() throws Exception {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("local");
        MockMvc mockMvc = build(new ApiSecurityProperties(""), env);

        mockMvc.perform(post("/api/duplicates/detect"))
                .andExpect(status().isOk());
    }

    @Test
    void mutatingRequestRequiresMatchingKeyWhenConfigured() throws Exception {
        MockMvc mockMvc = build(new ApiSecurityProperties("secret"), new MockEnvironment());

        mockMvc.perform(post("/api/duplicates/detect"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/duplicates/detect").header("X-API-Key", "wrong"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/duplicates/detect").header("X-API-Key", "secret"))
                .andExpect(status().isOk());
    }

    @Test
    void getRequestsRemainOpen() throws Exception {
        MockMvc mockMvc = build(new ApiSecurityProperties("secret"), new MockEnvironment());

        mockMvc.perform(get("/api/duplicates"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk());
    }

    private MockMvc build(ApiSecurityProperties properties, MockEnvironment environment) {
        ApiKeyAuthFilter filter = new ApiKeyAuthFilter(properties, environment, objectMapper);
        return MockMvcBuilders.standaloneSetup(new TestController())
                .addFilters(filter)
                .build();
    }

    @RestController
    static class TestController {
        @PostMapping("/api/duplicates/detect")
        String detect() {
            return "ok";
        }

        @GetMapping("/api/duplicates")
        String list() {
            return "ok";
        }

        @GetMapping("/api/health")
        String health() {
            return "ok";
        }
    }
}
