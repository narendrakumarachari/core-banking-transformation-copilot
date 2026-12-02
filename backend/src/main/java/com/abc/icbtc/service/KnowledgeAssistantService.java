package com.abc.icbtc.service;

import com.abc.icbtc.domain.AskRecord;
import com.abc.icbtc.repository.AskRecordRepository;
import com.abc.icbtc.service.llm.GeminiLlmProvider;
import com.abc.icbtc.service.llm.LlmOutputValidator;
import com.abc.icbtc.service.llm.LlmProvider;
import com.abc.icbtc.service.llm.RetrievedChunk;
import com.abc.icbtc.web.dto.AskResponse;
import com.abc.icbtc.web.dto.CitationResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The Knowledge Assistant: retrieve → generate → cite. Answers are always
 * labelled demo/mock and carry the disclaimer that they are unverified
 * until a human checks them against the cited sources. When nothing
 * relevant is retrieved, the answer says so and citations are empty —
 * the assistant never fabricates citations or facts.
 *
 * <p>Every ask is persisted as an {@link AskRecord}
 * so feedback can be attached to it; the record id is returned as
 * the additive {@code askId} field of the response. No other part of the
 * response shape changed.
 *
 * <p>the question is screened for prompt-injection
 * patterns ({@link PromptInjectionScreen}) before any retrieval or LLM
 * call — a match is rejected with 400 and the rejection is audited. The
 * returned answer is validated ({@link LlmOutputValidator}) before it is
 * returned: a failed validation raises a 502 and never falls back to
 * another provider.
 */
@Service
public class KnowledgeAssistantService {

    public static final String DISCLAIMER =
            "Demo AI answer — verify against the source documents before acting.";

    public static final String NO_SOURCE_ANSWER =
            "I could not find any relevant information in the ABC Bank "
            + "knowledge base for that question. Please rephrase your "
            + "question or ask about a documented topic, such as the "
            + "Savings Account, payment failures, loan origination, "
            + "data migration, the nightly batch, or KYC onboarding.";

    private final RetrievalService retrievalService;
    private final LlmProvider llmProvider;
    private final AskRecordRepository askRecords;
    private final ObjectMapper objectMapper;
    private final AuditService auditService;

    public KnowledgeAssistantService(RetrievalService retrievalService, LlmProvider llmProvider,
                                     AskRecordRepository askRecords, ObjectMapper objectMapper,
                                     AuditService auditService) {
        this.retrievalService = retrievalService;
        this.llmProvider = llmProvider;
        this.askRecords = askRecords;
        this.objectMapper = objectMapper;
        this.auditService = auditService;
    }

    @Transactional
    public AskResponse ask(String question) {
        // screen for prompt injection BEFORE any retrieval
        // or LLM call. A rejected question is audited and never reaches the
        // provider; the 400 comes from IllegalArgumentException via the
        // global exception handler.
        Optional<String> injection = PromptInjectionScreen.findMatch(question);
        if (injection.isPresent()) {
            auditService.recordRejectedAsk(currentUsername(), injection.get(), question);
            throw new IllegalArgumentException(
                    "This question was rejected because it contains an instruction "
                    + "that tries to override the assistant (matched: '"
                    + injection.get() + "'). Please rephrase your question.");
        }
        List<RetrievedChunk> chunks = retrievalService.retrieve(question);
        AskResponse response;
        AskResponse.Grounding groundingResult = null;
        if (chunks.isEmpty()) {
            response = new AskResponse(NO_SOURCE_ANSWER, List.of(), 0.0,
                    llmProvider.providerId(), llmProvider.model(), DISCLAIMER, null);
        } else {
            // the Gemini provider answers in structured
            // {answer, confidence} form. Its own confidence is used when the
            // response parsed; when parsing fell back to raw text the
            // confidence is absent and the retrieval-score average is used
            // instead, exactly as before. The response shape and the askId
            // persistence are unchanged.
            String answer;
            Double structuredConfidence = null;
            if (llmProvider instanceof GeminiLlmProvider gemini) {
                GeminiLlmProvider.StructuredResult result =
                        gemini.generateStructured(question, chunks);
                answer = result.answer();
                structuredConfidence = result.confidence();
            } else {
                answer = llmProvider.generate(question, chunks);
            }
            // validate the provider's answer before it is
            // returned. A failure raises a 502 (LlmException) and never
            // falls back to another provider.
            answer = LlmOutputValidator.validate(answer);
            // deterministic grounding check. Citations are the chunks the
            // answer actually used (supporting a sentence or named in a [Title]
            // marker), not every retrieved chunk; confidence is capped by the
            // faithfulness score.
            com.abc.icbtc.service.ai.GroundingChecker.Report grounding =
                    com.abc.icbtc.service.ai.GroundingChecker.check(answer, chunks);
            List<RetrievedChunk> cited = grounding.usedChunkIds().isEmpty() ? chunks
                    : chunks.stream().filter(c -> grounding.usedChunkIds().contains(c.chunkId())).toList();
            groundingResult = new AskResponse.Grounding(grounding.faithfulness(), grounding.checkedSentences(),
                    grounding.supportedSentences(), grounding.unsupportedSentences(), grounding.grounded(),
                    chunks.size(), cited.size());
            List<CitationResponse> citations = cited.stream()
                    .map(c -> new CitationResponse(c.chunkId(), c.documentId(), c.documentTitle(),
                            c.source(), c.excerpt(), c.score()))
                    .toList();
            double confidence;
            if (structuredConfidence != null) {
                confidence = Math.round(
                        Math.min(1.0, Math.max(0.0, structuredConfidence)) * 100.0) / 100.0;
            } else {
                confidence = chunks.stream().mapToDouble(RetrievedChunk::score).average().orElse(0.0);
                confidence = Math.round(Math.min(1.0, Math.max(0.0, confidence)) * 100.0) / 100.0;
            }
            confidence = Math.min(confidence, grounding.faithfulness());
            response = new AskResponse(answer, citations, confidence,
                    llmProvider.providerId(), llmProvider.model(), DISCLAIMER, null, groundingResult);
        }
        AskRecord record = askRecords.save(new AskRecord(
                question, response.answer(), response.confidence(),
                response.provider(), response.model(),
                citationsJson(response.citations()), currentUsername()));
        return new AskResponse(response.answer(), response.citations(), response.confidence(),
                response.provider(), response.model(), response.disclaimer(), record.getId(),
                response.grounding());
    }

    private String currentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null || authentication.getName() == null
                ? "anonymous" : authentication.getName();
    }

    private String citationsJson(List<CitationResponse> citations) {
        try {
            return objectMapper.writeValueAsString(citations);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialise ask citations", ex);
        }
    }
}
