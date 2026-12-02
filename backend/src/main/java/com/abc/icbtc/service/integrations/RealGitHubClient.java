package com.abc.icbtc.service.integrations;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Real GitHub client, using only {@code java.net.http} (no new
 * dependency). Only created when {@code icbtc.github.enabled=true}
 * (env {@code ICBTC_GITHUB_ENABLED}); the token comes from
 * {@code ICBTC_GITHUB_TOKEN} and is never logged or stored. When the
 * client is enabled but the token is missing, every call fails with
 * {@link IntegrationUnavailableException} — it never silently falls
 * back to the mock.
 */
@Service
@ConditionalOnProperty(name = "icbtc.github.enabled", havingValue = "true")
public class RealGitHubClient implements GitHubClient {

    private static final String API_BASE = "https://api.github.com";

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final String token;

    public RealGitHubClient(ObjectMapper objectMapper,
                            @Value("${icbtc.github.token:}") String token) {
        this.httpClient = HttpClient.newHttpClient();
        this.objectMapper = objectMapper;
        this.token = token;
    }

    @Override
    public List<Map<String, Object>> listRepos() {
        return get("/user/repos?per_page=100", "GitHub repositories");
    }

    @Override
    public List<Map<String, Object>> listContents(String owner, String repo, String path) {
        String suffix = (path == null || path.isBlank()) ? "" : "/" + path;
        return get("/repos/" + owner + "/" + repo + "/contents" + suffix,
                "GitHub contents for " + owner + "/" + repo);
    }

    @Override
    public String source() {
        return "github";
    }

    private List<Map<String, Object>> get(String path, String what) {
        requireToken();
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(API_BASE + path))
                    .header("Accept", "application/vnd.github+json")
                    .header("Authorization", "Bearer " + token)
                    .GET()
                    .build();
            HttpResponse<String> response =
                    httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IntegrationUnavailableException(
                        "GitHub API returned HTTP " + response.statusCode()
                        + " for " + what);
            }
            return objectMapper.readValue(response.body(),
                    new TypeReference<List<Map<String, Object>>>() {
                    });
        } catch (IntegrationUnavailableException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IntegrationUnavailableException(
                    "Could not reach the GitHub API for " + what + ": " + ex.getMessage());
        }
    }

    private void requireToken() {
        if (token == null || token.isBlank()) {
            throw new IntegrationUnavailableException(
                    "GitHub integration is enabled (icbtc.github.enabled=true) but no "
                    + "GitHub token is configured — set the ICBTC_GITHUB_TOKEN "
                    + "environment variable. Refusing to fall back to mock data.");
        }
    }
}
