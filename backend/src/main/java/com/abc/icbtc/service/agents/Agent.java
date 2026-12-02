package com.abc.icbtc.service.agents;

import com.abc.icbtc.domain.AgentRun;

/**
 * Contract for a specialised ICBTC agent. An agent is a small,
 * deterministic, explainable unit of work: it runs against one application
 * from the inventory and persists an {@link AgentRun} with its findings.
 * Nothing an agent produces is verified until a human approves the
 * resulting recommendation.
 */
public interface Agent {

    /** Stable identifier, e.g. "legacy-code-analysis". */
    String agentId();

    /** Human-readable name shown in the UI and audit log. */
    String displayName();

    /**
     * Executes the agent against the named application and persists the
     * run. Unknown application names must fail with
     * {@link java.util.NoSuchElementException} (mapped to 404).
     */
    AgentRun execute(String applicationName, String requestedBy);
}
