package com.abc.icbtc.service.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.abc.icbtc.service.RetrievalService;
import java.util.List;
import org.junit.jupiter.api.Test;

/** the document-retrieval tool delegates to RetrievalService. */
class DocumentRetrievalToolsTest {

    @Test
    void retrieveDocumentsDelegatesToRetrievalService() {
        RetrievalService retrieval = mock(RetrievalService.class);
        List<RetrievedChunk> chunks = List.of(
                new RetrievedChunk(1L, 10L, "Savings Guide", "guide.pdf", "excerpt", 0.9));
        when(retrieval.retrieve("savings rate")).thenReturn(chunks);

        DocumentRetrievalTools tools = new DocumentRetrievalTools(retrieval);
        assertThat(tools.retrieveDocuments("savings rate")).isEqualTo(chunks);
        verify(retrieval).retrieve("savings rate");
    }
}
