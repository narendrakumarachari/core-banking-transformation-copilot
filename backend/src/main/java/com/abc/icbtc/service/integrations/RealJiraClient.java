package com.abc.icbtc.service.integrations;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Real Jira client, using only {@code java.net.http} (no new
 * dependency). Only created when {@code icbtc.jira.enabled=true}
 * (env {@code ICBTC_JIRA_ENABLED}); the base URL comes from
 * {@code ICBTC_JIRA_BASE_URL} and the token from
 * {@code ICBTC_JIRA_TOKEN}, neither ever logged or stored. When the
 * client is enabled but the token or base URL is missing, every call
 * fails with {@link IntegrationUnavailableException} — it never
 * silently falls back to the mock.
 */
@Service
@ConditionalOnProperty(name = "icbtc.jira.enabled", havingValue = "true")
public class RealJiraClient implements JiraClient {

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final String token;

    public RealJiraClient(ObjectMapper objectMapper,
                          @Value("${icbtc.jira.base-url:}") String baseUrl,
                          @Value("${icbtc.jira.token:}") String token) {
        this.httpClient = HttpClient.newHttpClient();
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl;
        this.token = token;
    }

    @Override
    public List<Map<String, Object>> listIssues(String projectKey) {
        requireConfig();
        try {
            String jql = URLEncoder.encode("project = " + projectKey, StandardCharsets.UTF_8);
            String url = baseUrl.replaceAll("/$", "")
                    + "/rest/api/3/search?jql=" + jql + "&maxResults=50";
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Accept", "application/json")
                    .header("Authorization", "Bearer " + token)
                    .GET()
                    .build();
            HttpResponse<String> response =
                    httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IntegrationUnavailableException(
                        "Jira API returned HTTP " + response.statusCode()
                        + " for project " + projectKey);
            }
            JsonNode root = objectMapper.readTree(response.body());
            List<Map<String, Object>> issues = new ArrayList<>();
            for (JsonNode node : root.path("issues")) {
                Map<String, Object> issue = new LinkedHashMap<>();
                issue.put("key", node.path("key").asText());
                issue.put("summary", node.path("fields").path("summary").asText());
                issue.put("type", node.path("fields").path("issuetype").path("name").asText());
                issue.put("status", node.path("fields").path("status").path("name").asText());
                issue.put("priority", node.path("fields").path("priority").path("name").asText());
                issues.add(issue);
            }
            return issues;
        } catch (IntegrationUnavailableException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IntegrationUnavailableException(
                    "Could not reach the Jira API for project " + projectKey
                    + ": " + ex.getMessage());
        }
    }

    @Override
    public String source() {
        return "jira";
    }

    private void requireConfig() {
        if (baseUrl == null || baseUrl.isBlank() || token == null || token.isBlank()) {
            throw new IntegrationUnavailableException(
                    "Jira integration is enabled (icbtc.jira.enabled=true) but no "
                    + "Jira base URL and/or token is configured — set the "
                    + "ICBTC_JIRA_BASE_URL and ICBTC_JIRA_TOKEN environment "
                    + "variables. Refusing to fall back to mock data.");
        }
    }
}
