package com.smartdup.service;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Produces the SHA-256 content hash stored in
 * {@code record_embeddings.content_hash}.
 *
 * <p>The hash is the change detector for the embedding pipeline: an active
 * embedding is reused only when its hash equals the hash of the current
 * canonical customer text.</p>
 */
@Service
public class ContentHashService {

    public String sha256(String content) {
        if (content == null) {
            throw new IllegalArgumentException("content must not be null");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            // Every Java runtime is required to provide SHA-256.
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }
}
