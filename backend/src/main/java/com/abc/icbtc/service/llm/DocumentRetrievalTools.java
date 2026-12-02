package com.abc.icbtc.service.llm;

import com.abc.icbtc.service.RetrievalService;
import java.util.List;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * Spring AI tool calling: exposes the existing
 * {@link RetrievalService} as a tool the ChatModel may call back into.
 *
 * <p>Wiring: registered on the ChatClient used by
 * {@link GeminiLlmProvider}. The knowledge-ask path deliberately stays
 * retrieval-first — {@code KnowledgeAssistantService} retrieves the top
 * chunks and passes them as the prompt's user-message context before the
 * model is called, so the answer is grounded even if the model never calls
 * a tool. The tool exists for the cases retrieval-first cannot cover: if
 * the supplied context turns out to be insufficient mid-generation, the
 * model can ask for more documents (for example with a rephrased question)
 * instead of guessing. It is a read-only lookup over the same knowledge
 * base and the same scoring; it never writes, never calls the model, and
 * never reaches outside the knowledge base.
 */
@Component
public class DocumentRetrievalTools {

    private final RetrievalService retrievalService;

    public DocumentRetrievalTools(RetrievalService retrievalService) {
        this.retrievalService = retrievalService;
    }

    @Tool(description = "Search the ABC Bank knowledge base for documents relevant "
            + "to the given question. Returns the most relevant chunks with their "
            + "document titles, sources, excerpts and relevance scores. Use it when "
            + "the sources already provided do not contain the answer, or to check "
            + "an additional angle of the question. Never invent facts or citations "
            + "beyond what this tool returns.")
    public List<RetrievedChunk> retrieveDocuments(
            @ToolParam(description = "The question or search phrase to look up "
                    + "in the knowledge base, for example 'Savings Account interest rate'.")
            String question) {
        return retrievalService.retrieve(question);
    }
}
