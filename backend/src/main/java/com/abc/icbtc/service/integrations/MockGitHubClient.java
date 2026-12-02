package com.abc.icbtc.service.integrations;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * MOCK GitHub client (default). Returns deterministic fake data for the
 * fictional ABC Bank repositories — clearly labelled mock in every
 * response. Used whenever {@code icbtc.github.enabled} is not true.
 */
@Service
@ConditionalOnProperty(name = "icbtc.github.enabled", havingValue = "false", matchIfMissing = true)
public class MockGitHubClient implements GitHubClient {

    private static final List<Map<String, Object>> REPOS = List.of(
            repo("abc-bank", "savings-account",
                    "Legacy COBOL Savings Account system (fictional ABC Bank demo data)",
                    "COBOL"),
            repo("abc-bank", "payment-engine",
                    "Legacy Payment Engine batch system (fictional ABC Bank demo data)",
                    "COBOL"));

    private static final Map<String, List<Map<String, Object>>> CONTENTS = Map.of(
            "abc-bank/savings-account", List.of(
                    file("SAVINGS.CBL", "file", 48210),
                    file("INTEREST.CBL", "file", 12940),
                    file("CUSTOMER.CPY", "file", 3210),
                    file("README.md", "file", 1840),
                    file("batch", "dir", 0)),
            "abc-bank/payment-engine", List.of(
                    file("PAYMENT.CBL", "file", 61500),
                    file("BATCHCTL.CBL", "file", 8740),
                    file("README.md", "file", 1520)));

    private static Map<String, Object> repo(String owner, String name, String description,
                                            String language) {
        Map<String, Object> repo = new LinkedHashMap<>();
        repo.put("owner", owner);
        repo.put("name", name);
        repo.put("fullName", owner + "/" + name);
        repo.put("description", description);
        repo.put("language", language);
        repo.put("mock", true);
        return repo;
    }

    private static Map<String, Object> file(String name, String type, long size) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("name", name);
        entry.put("type", type);
        entry.put("size", size);
        entry.put("mock", true);
        return entry;
    }

    @Override
    public List<Map<String, Object>> listRepos() {
        return REPOS;
    }

    @Override
    public List<Map<String, Object>> listContents(String owner, String repo, String path) {
        // The mock only models the two demo repositories at their root.
        if (path != null && !path.isBlank()) {
            return List.of();
        }
        return CONTENTS.getOrDefault(owner + "/" + repo, List.of());
    }

    @Override
    public String source() {
        return "mock";
    }
}
