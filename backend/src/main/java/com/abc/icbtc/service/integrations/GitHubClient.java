package com.abc.icbtc.service.integrations;

import java.util.List;
import java.util.Map;

/**
 * GitHub access. Two implementations: {@link MockGitHubClient}
 * (default — deterministic fake data, clearly labelled mock) and
 * {@link RealGitHubClient} (behind {@code icbtc.github.enabled=true}).
 * No tokens or secrets are ever stored here; the real client reads its
 * token only from the environment.
 */
public interface GitHubClient {

    /** Repositories visible to the configured account. */
    List<Map<String, Object>> listRepos();

    /** File/directory listing for one repository path ("" = repository root). */
    List<Map<String, Object>> listContents(String owner, String repo, String path);

    /** Where the data came from: "mock" or "github". */
    String source();
}
