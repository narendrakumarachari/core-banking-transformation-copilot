package com.abc.icbtc.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Embedding abstraction. ships only the deterministic mock:
 * a 384-dimensional, L2-normalised, hash-based embedding — the same text
 * always produces the same vector, with no network and no model download.
 * A real embedding model plugs in here later behind this interface.
 */
public interface EmbeddingService {

    /** Embedding dimensionality (384, matching common small models). */
    int DIMENSIONS = 384;

    /** Embeds text into a normalised vector of length {@link #DIMENSIONS}. */
    float[] embed(String text);

    /** Serialises a vector for storage in {@code knowledge_chunks.embedding_json}. */
    String serialize(float[] vector);

    /** Parses a stored embedding back into a vector. */
    float[] deserialize(String json);
}
