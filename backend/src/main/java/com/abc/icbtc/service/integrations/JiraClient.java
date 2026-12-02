package com.abc.icbtc.service.integrations;

import java.util.List;
import java.util.Map;

/**
 * Jira access. Two implementations: {@link MockJiraClient}
 * (default — deterministic fake data, clearly labelled mock) and
 * {@link RealJiraClient} (behind {@code icbtc.jira.enabled=true}).
 */
public interface JiraClient {

    /** Issues for one Jira project key (e.g. "ABC"). */
    List<Map<String, Object>> listIssues(String projectKey);

    /** Where the data came from: "mock" or "jira". */
    String source();
}
