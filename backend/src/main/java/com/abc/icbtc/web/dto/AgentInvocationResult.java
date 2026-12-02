package com.abc.icbtc.web.dto;

/** One agent invocation inside an orchestration response. */
public record AgentInvocationResult(
        String agentType,
        String targetName,
        String status,
        String summary) {
}
