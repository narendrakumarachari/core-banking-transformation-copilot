package com.abc.icbtc.web;

import com.abc.icbtc.service.llm.LlmProvider;
import com.abc.icbtc.web.dto.SystemInfoResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Runtime system information. Authenticated, any role.
 * The provider and model come from the resolved {@link LlmProvider} bean,
 * so the response always matches the provider the application actually
 * runs with — the frontend can label the AI provider honestly instead of
 * hard-coding "mock provider" on every page.
 */
@RestController
@RequestMapping("/api/v1/system")
public class SystemController {

    private final LlmProvider llmProvider;
    private final String version;

    public SystemController(LlmProvider llmProvider,
                            @Value("${icbtc.version:0.1.0-SNAPSHOT}") String version) {
        this.llmProvider = llmProvider;
        this.version = version;
    }

    /**
     * cached — provider, model and version are fixed for the
     * life of the process, so this is safe to cache and never goes stale.
     */
    @Cacheable("systemInfo")
    @GetMapping("/info")
    public ResponseEntity<SystemInfoResponse> info() {
        return ResponseEntity.ok(new SystemInfoResponse(
                llmProvider.providerId(), llmProvider.model(), version));
    }
}
