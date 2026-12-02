package com.abc.icbtc.service.ai;

import com.abc.icbtc.domain.KnowledgeChunk;
import com.abc.icbtc.domain.KnowledgeDocument;
import com.abc.icbtc.repository.KnowledgeChunkRepository;
import com.abc.icbtc.repository.KnowledgeDocumentRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business-rule extraction from knowledge documents, including uploads (gap B
 * area A "no business-rule extraction from uploaded docs via AI"). The LLM
 * (when configured) or a pattern-based rule engine finds obligations,
 * prohibitions, limits, rates, deadlines and conditions, each quoted from its
 * source sentence. Every LLM rule is kept only if its quoted sentence really
 * occurs in the document (anti-hallucination check).
 */
@Service
public class BusinessRuleExtractionService {

    public static final String RULE_SET = "rule-extraction-patterns@v1";

    private final KnowledgeDocumentRepository documents;
    private final KnowledgeChunkRepository chunks;
    private final AiReasoner reasoner;

    public BusinessRuleExtractionService(KnowledgeDocumentRepository documents, KnowledgeChunkRepository chunks,
                                         AiReasoner reasoner) {
        this.documents = documents;
        this.chunks = chunks;
        this.reasoner = reasoner;
    }

    public record Rule(String rule, String type, String sourceSentence) {
    }

    public record Extraction(Long documentId, String documentTitle, List<Rule> rules, int droppedUnquoted,
                             AiReasoner.Provenance provenance) {
    }

    public record LlmRules(List<Rule> rules) {
    }

    @Transactional(readOnly = true)
    public Extraction extract(Long documentId) {
        KnowledgeDocument doc = documents.findById(documentId)
                .orElseThrow(() -> new NoSuchElementException("Document " + documentId + " not found"));
        String content = chunks.findAll().stream()
                .filter(c -> c.getDocument().getId().equals(documentId))
                .sorted(Comparator.comparing(KnowledgeChunk::getId))
                .map(KnowledgeChunk::getContent).collect(Collectors.joining("\n"));
        var ai = reasoner.reason("rule-extraction", "v1", Map.of("title", doc.getTitle(),
                "content", content.length() > 12000 ? content.substring(0, 12000) : content), LlmRules.class);
        if (ai.isPresent() && ai.get().value().rules() != null) {
            String normalised = normalise(content);
            List<Rule> kept = new ArrayList<>();
            int dropped = 0;
            for (Rule r : ai.get().value().rules()) {
                if (r.sourceSentence() != null && normalised.contains(normalise(r.sourceSentence()))) {
                    kept.add(r);
                } else {
                    dropped++;
                }
            }
            return new Extraction(documentId, doc.getTitle(), kept, dropped, ai.get().provenance());
        }
        return new Extraction(documentId, doc.getTitle(), ruleExtract(content), 0,
                AiReasoner.Provenance.rules(RULE_SET));
    }

    static List<Rule> ruleExtract(String content) {
        List<Rule> out = new ArrayList<>();
        for (String sentence : content.split("(?<=[.!?])\\s+|\\n+")) {
            String s = sentence.trim();
            if (s.length() < 15) {
                continue;
            }
            String l = s.toLowerCase(Locale.ROOT);
            String type = null;
            if (l.matches(".*\\b(must not|shall not|may not|never|prohibited|not permitted)\\b.*")) {
                type = "PROHIBITION";
            } else if (l.matches(".*\\d+(\\.\\d+)?\\s*(%|percent).*")) {
                type = "RATE";
            } else if (l.matches(".*\\bwithin\\s+\\w+\\s+(business\\s+)?(day|days|hour|hours|minutes)\\b.*")) {
                type = "DEADLINE";
            } else if (l.matches(".*\\b(up to|maximum|minimum|limit|at most|at least|no more than|exceed)\\b.*")) {
                type = "LIMIT";
            } else if (l.matches(".*\\b(if|when|unless|only if|provided that)\\b.*")
                    && l.matches(".*\\b(must|shall|will|is|are)\\b.*")) {
                type = "CONDITION";
            } else if (l.matches(".*\\b(must|shall|required|is required to|are required to)\\b.*")) {
                type = "OBLIGATION";
            }
            if (type != null) {
                out.add(new Rule(s.length() > 220 ? s.substring(0, 217) + "..." : s, type, s));
            }
        }
        return out;
    }

    private static String normalise(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").replaceAll("[^a-z0-9% ]", "").trim();
    }
}
