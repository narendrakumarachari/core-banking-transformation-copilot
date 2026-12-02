package com.abc.icbtc.web;

import com.abc.icbtc.common.ApiError;
import com.abc.icbtc.service.integrations.GitHubClient;
import com.abc.icbtc.service.integrations.IntegrationUnavailableException;
import com.abc.icbtc.service.integrations.JiraClient;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * GitHub and Jira integration endpoints. Every response
 * carries "source": "mock" (deterministic fake data — the default, used
 * whenever the real integration is not enabled) or "github"/"jira" (the
 * real client). When the real client is enabled but its token is
 * missing, the endpoint answers 503 and never silently falls back to
 * the mock.
 */
@RestController
@RequestMapping("/api/v1/integrations")
public class IntegrationController {

    private final GitHubClient gitHubClient;
    private final JiraClient jiraClient;

    public IntegrationController(GitHubClient gitHubClient, JiraClient jiraClient) {
        this.gitHubClient = gitHubClient;
        this.jiraClient = jiraClient;
    }

    @GetMapping("/github/repos")
    public ResponseEntity<Map<String, Object>> listRepos() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("source", gitHubClient.source());
        body.put("repos", gitHubClient.listRepos());
        return ResponseEntity.ok(body);
    }

    @GetMapping("/github/repos/{owner}/{repo}/contents")
    public ResponseEntity<Map<String, Object>> listContents(
            @PathVariable String owner,
            @PathVariable String repo,
            @RequestParam(required = false, defaultValue = "") String path) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("source", gitHubClient.source());
        body.put("owner", owner);
        body.put("repo", repo);
        body.put("path", path);
        body.put("contents", gitHubClient.listContents(owner, repo, path));
        return ResponseEntity.ok(body);
    }

    @GetMapping("/jira/issues")
    public ResponseEntity<Map<String, Object>> listIssues(
            @RequestParam(defaultValue = "ABC") String project) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("source", jiraClient.source());
        body.put("project", project);
        body.put("issues", jiraClient.listIssues(project));
        return ResponseEntity.ok(body);
    }

    /**
     * A real integration was requested but is not usable (e.g. its token
     * is missing): 503 with a clear message, never a silent mock fallback.
     */
    @ExceptionHandler(IntegrationUnavailableException.class)
    public ResponseEntity<ApiError> handleIntegrationUnavailable(
            IntegrationUnavailableException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new ApiError(Instant.now(), HttpStatus.SERVICE_UNAVAILABLE.value(),
                        "Integration unavailable", ex.getMessage(), request.getRequestURI()));
    }
}
