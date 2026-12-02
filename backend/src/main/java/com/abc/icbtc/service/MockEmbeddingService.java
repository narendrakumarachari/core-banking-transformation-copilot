package com.abc.icbtc.service;

import com.abc.icbtc.service.llm.Tokenizer;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Deterministic hash-based embeddings. Each token contributes to three
 * pseudo-random dimensions (derived from its SHA-256 hash), so texts that
 * share vocabulary end up with similar vectors and unrelated texts do not.
 * The vector is L2-normalised, so cosine similarity is a plain dot product.
 * No network, no model, no state — the same text always embeds identically.
 */
@Component
public class MockEmbeddingService implements EmbeddingService {

    private final ObjectMapper objectMapper;

    public MockEmbeddingService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /** Dimensions for hashed tokens; the last {@link #CONCEPT_DIMENSIONS} are reserved for concepts. */
    static final int CONCEPT_DIMENSIONS = 64;
    static final int TOKEN_DIMENSIONS = DIMENSIONS - CONCEPT_DIMENSIONS;

    @Override
    public float[] embed(String text) {
        float[] vector = new float[DIMENSIONS];
        List<String> tokens = Tokenizer.tokens(text);
        if (tokens.isEmpty()) {
            return vector;
        }
        MessageDigest digest = sha256();
        for (String token : tokens) {
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            // Three dimensions per token, from three independent hash pairs.
            for (int k = 0; k < 3; k++) {
                int index = ((hash[2 * k] & 0xff) << 8 | (hash[2 * k + 1] & 0xff)) % TOKEN_DIMENSIONS;
                vector[index] += 1.0f;
            }
            // banking concept expansion. Synonyms share a concept
            // dimension ("deposits"/"savings", "rate of return"/"interest"), so
            // paraphrased questions still land near the right chunks.
            String concept = com.abc.icbtc.service.ai.BankingLexicon.conceptOf(token);
            if (concept != null) {
                byte[] c = digest.digest(("concept:" + concept).getBytes(StandardCharsets.UTF_8));
                for (int k = 0; k < 2; k++) {
                    int index = TOKEN_DIMENSIONS + ((c[2 * k] & 0xff) << 8 | (c[2 * k + 1] & 0xff)) % CONCEPT_DIMENSIONS;
                    vector[index] += 1.0f;
                }
            }
        }
        float norm = 0.0f;
        for (float value : vector) {
            norm += value * value;
        }
        norm = (float) Math.sqrt(norm);
        if (norm > 0.0f) {
            for (int i = 0; i < vector.length; i++) {
                vector[i] /= norm;
            }
        }
        return vector;
    }

    @Override
    public String serialize(float[] vector) {
        try {
            return objectMapper.writeValueAsString(vector);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialise embedding", ex);
        }
    }

    @Override
    public float[] deserialize(String json) {
        try {
            return objectMapper.readValue(json, float[].class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to parse stored embedding", ex);
        }
    }

    private MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }
}
