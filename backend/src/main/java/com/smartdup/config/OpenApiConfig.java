package com.smartdup.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI smartDupOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Smart Duplicate Detection API")
                        .version("0.1.0")
                        .description("""
                                Backend for the Smart Duplicate Detection System.

                                It exposes the synthetic customer dataset, the (currently empty)
                                product catalogue, duplicate candidate pairs, aggregate dashboard
                                counters, customer embedding generation backed by Ollama
                                (nomic-embed-text, 768 dimensions), pgvector-backed candidate
                                retrieval with read-only hybrid duplicate scoring, a human review
                                workflow with append-only history, and a controlled detection
                                endpoint (dry-run, or guarded persistence of PENDING pairs).

                                Validation is synthetic-only and duplicate persistence is not
                                production-authorized.
                                """)
                        .contact(new Contact().name("Smart Duplicate Detection Project"))
                        .license(new License().name("Academic project")))
                .addServersItem(new Server().url("/").description("Current host"));
    }
}
