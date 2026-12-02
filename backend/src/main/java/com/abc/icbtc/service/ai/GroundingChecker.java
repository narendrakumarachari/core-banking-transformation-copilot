package com.abc.icbtc.service.ai;

import com.abc.icbtc.service.llm.RetrievedChunk;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic faithfulness check for generated answers.
 *
 * <p>For every sentence of the answer it measures how many of the sentence's
 * content words (and all of its numbers) appear in the retrieved chunks. A
 * sentence is <em>supported</em> when at least {@value #SUPPORT_THRESHOLD} of
 * its content words occur in one chunk and every number it states appears in
 * that chunk. The report gives:
 * <ul>
 *   <li>{@code faithfulness}: supported sentences / checked sentences;</li>
 *   <li>{@code unsupportedSentences}: the sentences no chunk backs up;</li>
 *   <li>{@code usedChunkIds}: the chunks that actually support a sentence or
 *       are named in a {@code [Document Title]} citation marker, so the
 *       citations shown to the user are the ones the answer used, not every
 *       retrieved chunk.</li>
 * </ul>
 * Refusal sentences ("the sources do not contain…") are not penalised.
 */
public final class GroundingChecker {

    static final double SUPPORT_THRESHOLD = 0.6;
    private static final Pattern SENTENCE = Pattern.compile("[^.!?\\n]+[.!?]?");
    private static final Pattern WORD = Pattern.compile("[a-z][a-z0-9_-]{2,}");
    private static final Pattern NUMBER = Pattern.compile("\\d+(?:[.,]\\d+)?");
    private static final Pattern CITATION = Pattern.compile("\\[([^\\]]+)]");
    private static final Set<String> STOP = Set.of(
            "the", "and", "for", "are", "was", "were", "with", "that", "this", "from", "have", "has",
            "not", "but", "can", "will", "its", "their", "they", "them", "into", "which", "when", "what",
            "who", "how", "per", "any", "all", "also", "must", "should", "may", "abc", "bank", "you",
            "your", "our", "his", "her", "been", "being", "there", "these", "those", "than", "then",
            "each", "such", "only", "within", "after", "before", "over", "under", "about", "does");
    private static final List<String> REFUSALS = List.of(
            "do not contain", "does not contain", "not found in", "could not find", "no information",
            "not described", "do not describe", "does not describe", "not mention");

    private GroundingChecker() {
    }

    public record Report(double faithfulness, int checkedSentences, int supportedSentences,
                         List<String> unsupportedSentences, Set<Long> usedChunkIds) {
        public boolean grounded() {
            return unsupportedSentences.isEmpty();
        }
    }

    public static Report check(String answer, List<RetrievedChunk> chunks) {
        if (answer == null || answer.isBlank() || chunks == null || chunks.isEmpty()) {
            return new Report(1.0, 0, 0, List.of(), Set.of());
        }
        Set<Long> used = new LinkedHashSet<>();
        Matcher cm = CITATION.matcher(answer);
        while (cm.find()) {
            for (String title : cm.group(1).split("[,;]")) {
                String t = title.trim().toLowerCase(Locale.ROOT);
                for (RetrievedChunk c : chunks) {
                    if (c.documentTitle() != null && !t.isEmpty()
                            && c.documentTitle().toLowerCase(Locale.ROOT).contains(t)) {
                        used.add(c.chunkId());
                    }
                }
            }
        }
        List<String> unsupported = new ArrayList<>();
        int checked = 0;
        int supported = 0;
        Matcher sm = SENTENCE.matcher(CITATION.matcher(answer).replaceAll(" "));
        while (sm.find()) {
            String sentence = sm.group().trim();
            for (RetrievedChunk c : chunks) {
                if (c.documentTitle() != null) {
                    // A document title in the answer is a citation, not a claim.
                    sentence = sentence.replace(c.documentTitle(), " ").trim();
                }
            }
            if (isMeta(sentence)) {
                continue;
            }
            Set<String> words = words(sentence);
            if (words.size() < 3 || isRefusal(sentence)) {
                continue;
            }
            checked++;
            Set<String> numbers = numbers(sentence);
            RetrievedChunk best = null;
            double bestScore = 0;
            for (RetrievedChunk c : chunks) {
                String text = c.content().toLowerCase(Locale.ROOT);
                Set<String> chunkWords = words(text);
                long hits = words.stream().filter(chunkWords::contains).count();
                double score = (double) hits / words.size();
                boolean numbersOk = numbers.stream().allMatch(text::contains);
                if (numbersOk && score > bestScore) {
                    bestScore = score;
                    best = c;
                }
            }
            if (best != null && bestScore >= SUPPORT_THRESHOLD) {
                supported++;
                used.add(best.chunkId());
            } else {
                unsupported.add(sentence);
            }
        }
        double faithfulness = checked == 0 ? 1.0 : Math.round((double) supported / checked * 100.0) / 100.0;
        return new Report(faithfulness, checked, supported, List.copyOf(unsupported), used);
    }

    private static final List<String> META = List.of(
            "according to the abc bank knowledge base", "generated from the cited sources",
            "verify it against", "before acting on it", "based on the provided sources", "based on the sources");

    /** Framing and disclaimer sentences make no factual claim. */
    private static boolean isMeta(String sentence) {
        String s = sentence.toLowerCase(Locale.ROOT);
        return META.stream().anyMatch(s::contains);
    }

    private static boolean isRefusal(String sentence) {
        String s = sentence.toLowerCase(Locale.ROOT);
        return REFUSALS.stream().anyMatch(s::contains);
    }

    private static Set<String> words(String text) {
        Set<String> out = new HashSet<>();
        Matcher m = WORD.matcher(text.toLowerCase(Locale.ROOT));
        while (m.find()) {
            String w = m.group();
            if (!STOP.contains(w)) {
                out.add(w.endsWith("s") && w.length() > 4 ? w.substring(0, w.length() - 1) : w);
            }
        }
        // Normalise plural chunk words the same way.
        return out;
    }

    private static Set<String> numbers(String text) {
        Set<String> out = new HashSet<>();
        Matcher m = NUMBER.matcher(text);
        while (m.find()) {
            out.add(m.group());
        }
        return out;
    }
}
