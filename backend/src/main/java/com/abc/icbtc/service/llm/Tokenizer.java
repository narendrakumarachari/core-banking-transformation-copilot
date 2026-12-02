package com.abc.icbtc.service.llm;

import java.util.List;
import java.util.Set;

/**
 * Shared tokenisation for the mock embedding and retrieval layers.
 * Lower-cases, splits on non-alphanumeric characters, drops stopwords and
 * tokens shorter than two characters. Deterministic: the same text always
 * produces the same tokens, which is what makes the mock embeddings
 * deterministic too.
 */
public final class Tokenizer {

    private static final Set<String> STOPWORDS = Set.of(
            "a", "an", "the", "is", "are", "was", "were", "be", "been", "being",
            "of", "to", "in", "on", "for", "with", "and", "or", "at", "by",
            "from", "as", "it", "its", "this", "that", "these", "those",
            "what", "which", "who", "whom", "how", "when", "where", "why",
            "do", "does", "did", "can", "could", "should", "would", "will",
            "i", "you", "he", "she", "we", "they", "my", "your", "his", "her",
            "our", "their", "me", "him", "us", "them", "not", "no", "yes",
            "if", "then", "than", "so", "such", "into", "over", "under",
            "about", "after", "before", "between", "through", "during",
            "each", "other", "some", "any", "all", "both", "also", "very",
            "please", "tell", "give", "show", "explain", "describe");

    private Tokenizer() {
        // utility class
    }

    /** Ordered tokens (duplicates kept) for embedding. */
    public static List<String> tokens(String text) {
        if (text == null) {
            return List.of();
        }
        return java.util.Arrays.stream(text.toLowerCase().split("[^a-z0-9]+"))
                .filter(t -> t.length() >= 2)
                .filter(t -> !STOPWORDS.contains(t))
                .toList();
    }

    /** Distinct tokens for keyword overlap. */
    public static Set<String> tokenSet(String text) {
        return Set.copyOf(tokens(text));
    }
}
