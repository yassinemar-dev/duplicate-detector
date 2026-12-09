package com.smartdup.dto;

import com.smartdup.entity.RecordEmbedding;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "Stored embedding metadata for one customer")
public record CustomerEmbeddingResponse(
        @Schema(description = "Embedding row identifier", example = "1") Long id,
        @Schema(description = "Customer identifier", example = "1") Long customerId,
        @Schema(description = "Embedding model", example = "nomic-embed-text") String model,
        @Schema(description = "Vector dimension", example = "768") int dimensions,
        @Schema(description = "SHA-256 of the canonical customer text") String contentHash,
        @Schema(description = "Logical content version for this customer/model", example = "1") long entityVersion,
        @Schema(description = "True when this is the current vector", example = "true") boolean active,
        @Schema(description = "Generation outcome") EmbeddingGenerationStatus status,
        @Schema(description = "Creation timestamp (UTC)") OffsetDateTime createdAt) {

    public static CustomerEmbeddingResponse from(RecordEmbedding embedding,
                                                 EmbeddingGenerationStatus status) {
        return new CustomerEmbeddingResponse(
                embedding.getId(),
                embedding.getCustomerId(),
                embedding.getModel(),
                embedding.getDimensions() == null ? 0 : embedding.getDimensions(),
                embedding.getContentHash(),
                embedding.getEntityVersion() == null ? 0 : embedding.getEntityVersion(),
                embedding.isActive(),
                status,
                embedding.getCreatedAt());
    }
}
