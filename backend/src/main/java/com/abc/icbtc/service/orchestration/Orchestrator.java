package com.abc.icbtc.service.orchestration;

import com.abc.icbtc.web.dto.OrchestrateResponse;
import com.abc.icbtc.web.dto.OrchestrationRunResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Central AI orchestration layer.
 * One entry point that understands a request, works out
 * which of the nine agents are required, invokes them through their
 * existing services, and combines the results into a single traceable
 * response. The orchestrator never approves anything and never touches
 * the banking-domain tables.
 */
public interface Orchestrator {

    /**
     * Runs one orchestration: classify, invoke, combine, persist.
     *
     * @param request         the user's request text (required)
     * @param applicationName the application the request is about, when known
     * @param topic           the business topic, when known
     * @param requestedBy     the authenticated username
     */
    OrchestrateResponse orchestrate(String request, String applicationName,
                                    String topic, String requestedBy);

    /** Persisted orchestration runs, newest first is the caller's choice. */
    Page<OrchestrationRunResponse> listRuns(Pageable pageable);

    /** One persisted orchestration run, or throws NoSuchElementException. */
    OrchestrationRunResponse getRun(Long id);
}
