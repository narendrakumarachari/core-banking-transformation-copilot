package com.abc.icbtc.service.integrations;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * MOCK Jira client (default). Returns deterministic fake issues for the
 * fictional ABC Bank project "ABC" — clearly labelled mock in every
 * response. Used whenever {@code icbtc.jira.enabled} is not true.
 */
@Service
@ConditionalOnProperty(name = "icbtc.jira.enabled", havingValue = "false", matchIfMissing = true)
public class MockJiraClient implements JiraClient {

    private static final List<Map<String, Object>> ABC_ISSUES = List.of(
            issue("ABC-101", "Modernise Savings Account interest calculation",
                    "Task", "To Do", "HIGH"),
            issue("ABC-102", "Migrate Payment Engine batch to nightly Spring job",
                    "Story", "In Progress", "MEDIUM"),
            issue("ABC-103", "Document loan origination five-stage workflow",
                    "Task", "Done", "LOW"));

    private static Map<String, Object> issue(String key, String summary, String type,
                                             String status, String priority) {
        Map<String, Object> issue = new LinkedHashMap<>();
        issue.put("key", key);
        issue.put("summary", summary);
        issue.put("type", type);
        issue.put("status", status);
        issue.put("priority", priority);
        issue.put("mock", true);
        return issue;
    }

    @Override
    public List<Map<String, Object>> listIssues(String projectKey) {
        // The mock only models the fictional ABC project.
        if (projectKey == null || !projectKey.equalsIgnoreCase("ABC")) {
            return List.of();
        }
        return ABC_ISSUES;
    }

    @Override
    public String source() {
        return "mock";
    }
}
