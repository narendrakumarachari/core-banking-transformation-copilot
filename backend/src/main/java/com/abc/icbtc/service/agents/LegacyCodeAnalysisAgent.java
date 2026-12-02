package com.abc.icbtc.service.agents;

import com.abc.icbtc.domain.AgentRun;
import com.abc.icbtc.domain.LegacyCodeSample;
import com.abc.icbtc.repository.LegacyCodeSampleRepository;
import com.abc.icbtc.service.ApplicationInventoryService;
import com.abc.icbtc.web.dto.ApplicationSummary;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/**
 * Legacy Code Analysis Agent.
 *
 * <p>Deterministic and fully explainable: it reads the application's seeded
 * code samples and derives findings with documented heuristics — no LLM
 * call is involved, so the same code always produces the same analysis.
 *
 * <h2>Heuristics</h2>
 * <ul>
 *   <li>Languages: the distinct languages of the application's samples.</li>
 *   <li>Patterns: batch-job (BATCH / SCHEDULED / nightly batch), soap-endpoint
 *       (SOAP / WSDL / SOAPAction), hardcoded-business-rule (a line mentioning
 *       interest, rate, fee, limit, threshold, penalty or charge together with
 *       a numeric literal), database-call (EXEC SQL / SELECT / PreparedStatement
 *       / jdbc), file-io (FileInputStream / BufferedReader / COBOL READ / WRITE
 *       / flat file).</li>
 *   <li>Business rules: the matching lines themselves, quoted verbatim.</li>
 *   <li>Dependencies: known ABC Bank system names mentioned in the code, plus
 *       COBOL CALL targets.</li>
 *   <li>Complexity 1–10: base 3; +1 per extra language; +1 COBOL; +1 SOAP;
 *       +1 batch job; +1 over 120 lines; +1 with 3+ hardcoded rules; +1 with
 *       3+ dependencies; capped at 10.</li>
 *   <li>Security / suspicious patterns: hardcoded-password
 *       (a password literal assigned in code), weak-crypto (MD5, SHA-1,
 *       DES or RC4 requested from the crypto provider) and
 *       sql-concatenation (a SQL string literal concatenated with a
 *       variable instead of a bind parameter). Each match is also a risk
 *       flag and is cited in the file/line evidence.</li>
 *   <li>Dependency graph: one node per dependency plus
 *       the application itself, with an edge from the application to
 *       each dependency.</li>
 *   <li>Evidence: every business-rule and security-pattern
 *       line is cited with its source file, 1-based line number and a
 *       verbatim excerpt.</li>
 * </ul>
 */
@Service
public class LegacyCodeAnalysisAgent implements Agent {

    public static final String AGENT_ID = "legacy-code-analysis";

    private static final List<String> KNOWN_SYSTEMS = List.of(
            "Core Ledger", "Payment Gateway", "SWIFT", "ATM Switch", "Fraud Detection",
            "Customer Onboarding", "Internet Banking", "Batch Processing", "Credit Bureau",
            "KYC Service", "General Ledger", "Card Network", "Loan Management",
            "Savings Account", "Payment Engine");

    private static final Pattern RULE_LINE =
            Pattern.compile("(?i)\\b(interest|rate|fee|limit|threshold|penalty|charge)\\b.*\\d");
    private static final Pattern COBOL_CALL = Pattern.compile("(?i)CALL\\s+'([A-Z0-9-]+)'");

    /** a password literal assigned in code. */
    private static final Pattern HARDCODED_PASSWORD =
            Pattern.compile("(?i)\\b(password|passwd|pwd)\\b\\s*(=|IS)\\s*[\"'][^\"']+[\"']");
    /** a weak algorithm requested from the crypto provider. */
    private static final Pattern WEAK_CRYPTO = Pattern.compile(
            "(?i)(MessageDigest\\s*\\.\\s*getInstance\\s*\\(\\s*\"(MD5|SHA-1|SHA1)\""
                    + "|Cipher\\s*\\.\\s*getInstance\\s*\\(\\s*\"(DES|RC4|DESede))");
    /** a SQL string literal concatenated with a variable. */
    private static final Pattern SQL_CONCATENATION = Pattern.compile(
            "(?i)\"[^\"]*(SELECT|INSERT\\s+INTO|UPDATE|DELETE\\s+FROM)[^\"]*\"\\s*\\+");

    private final ApplicationInventoryService inventoryService;
    private final LegacyCodeSampleRepository samples;
    private final AgentRunService runService;
    private final ObjectMapper objectMapper;

    public LegacyCodeAnalysisAgent(ApplicationInventoryService inventoryService,
                                   LegacyCodeSampleRepository samples,
                                   AgentRunService runService,
                                   ObjectMapper objectMapper) {
        this.inventoryService = inventoryService;
        this.samples = samples;
        this.runService = runService;
        this.objectMapper = objectMapper;
    }

    @Override
    public String agentId() {
        return AGENT_ID;
    }

    @Override
    public String displayName() {
        return "Legacy Code Analysis Agent";
    }

    @Override
    public AgentRun execute(String applicationName, String requestedBy) {
        ApplicationSummary app = resolve(applicationName);
        AgentRun run = runService.start(AGENT_ID, "APPLICATION", app.id(), app.name(), requestedBy);
        AnalysisResult analysis = analyze(app);
        return complete(run, app, analysis);
    }

    /**
     * Analyses ad-hoc source code supplied in the run request
     * instead of the seeded samples. The code is analysed in
     * memory only — it is never persisted as a sample — and the run is
     * recorded against the named application like a normal run.
     */
    public AgentRun executeAdHoc(String applicationName, String sourceCode, String fileName,
                                 String requestedBy) {
        ApplicationSummary app = resolve(applicationName);
        AgentRun run = runService.start(AGENT_ID, "APPLICATION", app.id(), app.name(), requestedBy);
        AnalysisResult analysis = analyzeAdHoc(app, sourceCode, fileName);
        return complete(run, app, analysis);
    }

    private AgentRun complete(AgentRun run, ApplicationSummary app, AnalysisResult analysis) {
        String summary = analysis.hasSamples()
                ? "Analyzed %d lines across %d samples (%s); complexity %d/10"
                        .formatted(analysis.totalLines(), analysis.sampleCount(),
                                String.join(", ", analysis.languages()), analysis.complexityScore())
                : "No code samples available for " + app.name() + " — analysis based on inventory data only";
        return runService.complete(run, summary, toJson(analysis));
    }

    /** Runs the analysis without persisting a run (used by the Recommendation Agent). */
    public AnalysisResult analyze(ApplicationSummary app) {
        List<LegacyCodeSample> code = samples.findByApplicationName(app.name());
        return analyzeSamples(app, code);
    }

    /**
     * Analyses one ad-hoc code fragment. The language is
     * guessed from the file extension: .cbl/.cob/.cpy → COBOL, .java →
     * Java, .sql → SQL, anything else → Text.
     */
    public AnalysisResult analyzeAdHoc(ApplicationSummary app, String sourceCode, String fileName) {
        String name = fileName == null || fileName.isBlank() ? "ad-hoc.txt" : fileName.trim();
        String language = guessLanguage(name);
        return analyzeSamples(app,
                List.of(new LegacyCodeSample(app.name(), language, name, sourceCode)));
    }

    static String guessLanguage(String fileName) {
        String lower = fileName.toLowerCase();
        if (lower.endsWith(".cbl") || lower.endsWith(".cob") || lower.endsWith(".cpy")) {
            return "COBOL";
        }
        if (lower.endsWith(".java")) {
            return "Java";
        }
        if (lower.endsWith(".sql")) {
            return "SQL";
        }
        return "Text";
    }

    /** Shared analysis over a sample list (seeded samples or one ad-hoc fragment). */
    private AnalysisResult analyzeSamples(ApplicationSummary app, List<LegacyCodeSample> code) {
        if (code.isEmpty()) {
            int fallback = switch (app.riskLevel()) {
                case "HIGH" -> 6;
                case "MEDIUM" -> 4;
                default -> 3;
            };
            return new AnalysisResult(List.of(), 0, 0, List.of(), List.of(), List.of(),
                    fallback, "No code samples — complexity estimated from inventory risk level ("
                            + app.riskLevel() + ")",
                    List.of("No code samples available — recommendation based on inventory data only"),
                    false, Map.of("nodes", List.of(), "edges", List.of()), List.of());
        }

        List<String> languages = code.stream().map(LegacyCodeSample::getLanguage).distinct().toList();
        int totalLines = code.stream()
                .mapToInt(s -> (int) s.getContent().lines().filter(l -> !l.isBlank()).count())
                .sum();
        String joined = String.join("\n", code.stream().map(LegacyCodeSample::getContent).toList());
        String upper = joined.toUpperCase();

        List<String> patterns = new ArrayList<>();
        if (upper.contains("BATCH") || upper.contains("SCHEDULED") || upper.contains("NIGHTLY BATCH")) {
            patterns.add("batch-job");
        }
        if (upper.contains("SOAP") || upper.contains("WSDL") || upper.contains("SOAPACTION")) {
            patterns.add("soap-endpoint");
        }
        List<String> rules = extractRules(code);
        if (!rules.isEmpty()) {
            patterns.add("hardcoded-business-rule");
        }
        if (upper.contains("EXEC SQL") || upper.contains("SELECT") || upper.contains("PREPAREDSTATEMENT")
                || upper.contains("JDBC")) {
            patterns.add("database-call");
        }
        if (upper.contains("FILEINPUTSTREAM") || upper.contains("BUFFEREDREADER")
                || upper.contains("FLAT FILE") || upper.contains("FILES.READ")) {
            patterns.add("file-io");
        }
        // security / suspicious-pattern detection (deterministic regexes).
        patterns.addAll(detectSecurityPatterns(code));
        List<Map<String, String>> evidence = extractEvidence(code);

        List<String> dependencies = extractDependencies(joined, app.name());
        List<String> explanationParts = new ArrayList<>();
        explanationParts.add("base 3");
        int complexity = 3;
        if (languages.size() > 1) {
            complexity += languages.size() - 1;
            explanationParts.add("+" + (languages.size() - 1) + " extra language(s)");
        }
        if (languages.contains("COBOL")) {
            complexity += 1;
            explanationParts.add("+1 COBOL");
        }
        if (patterns.contains("soap-endpoint")) {
            complexity += 1;
            explanationParts.add("+1 SOAP endpoint");
        }
        if (patterns.contains("batch-job")) {
            complexity += 1;
            explanationParts.add("+1 batch job");
        }
        if (totalLines > 120) {
            complexity += 1;
            explanationParts.add("+1 over 120 lines");
        }
        if (rules.size() >= 3) {
            complexity += 1;
            explanationParts.add("+1 with 3+ hardcoded rules");
        }
        if (dependencies.size() >= 3) {
            complexity += 1;
            explanationParts.add("+1 with 3+ dependencies");
        }
        complexity = Math.min(10, complexity);

        List<String> riskFlags = new ArrayList<>();
        if (languages.contains("COBOL")) {
            riskFlags.add("COBOL codebase — scarce maintenance skills");
        }
        if (patterns.contains("soap-endpoint")) {
            riskFlags.add("SOAP endpoint — legacy protocol, no longer supported by new channels");
        }
        if (rules.size() >= 2) {
            riskFlags.add("Business rules hardcoded in source — changes require a code release");
        }
        if (patterns.contains("batch-job")) {
            riskFlags.add("Nightly batch dependency — constrained by the batch window");
        }
        if (patterns.contains("hardcoded-password")) {
            riskFlags.add("Hardcoded password in source — credential must be rotated and moved to a secret store");
        }
        if (patterns.contains("weak-crypto")) {
            riskFlags.add("Weak cryptography (MD5, SHA-1, DES or RC4) — replace with a current algorithm");
        }
        if (patterns.contains("sql-concatenation")) {
            riskFlags.add("SQL built by string concatenation — SQL-injection risk; use bind parameters");
        }
        if (complexity >= 8) {
            riskFlags.add("Very high complexity — re-architecture risk");
        }
        if (dependencies.size() >= 4) {
            riskFlags.add("Many downstream dependencies");
        }

        return new AnalysisResult(languages, totalLines, code.size(), patterns, rules,
                dependencies, complexity, String.join(", ", explanationParts), riskFlags, true,
                dependencyGraph(app.name(), dependencies), evidence);
    }

    /**
     * Dependency graph for the application: one node for
     * the application itself and one per dependency, with an edge from
     * the application to each dependency.
     */
    static Map<String, Object> dependencyGraph(String applicationName, List<String> dependencies) {
        List<Map<String, String>> nodes = new ArrayList<>();
        nodes.add(Map.of("id", applicationName, "label", applicationName, "type", "application"));
        List<Map<String, String>> edges = new ArrayList<>();
        for (String dependency : dependencies) {
            nodes.add(Map.of("id", dependency, "label", dependency, "type", "system"));
            edges.add(Map.of("from", applicationName, "to", dependency));
        }
        Map<String, Object> graph = new LinkedHashMap<>();
        graph.put("nodes", nodes);
        graph.put("edges", edges);
        return graph;
    }

    /**
     * Security / suspicious patterns present in the code.
     * Deterministic regexes over the sample text: hardcoded-password,
     * weak-crypto, sql-concatenation.
     */
    static List<String> detectSecurityPatterns(List<LegacyCodeSample> code) {
        List<String> found = new ArrayList<>();
        String joined = String.join("\n", code.stream().map(LegacyCodeSample::getContent).toList());
        if (HARDCODED_PASSWORD.matcher(joined).find()) {
            found.add("hardcoded-password");
        }
        if (WEAK_CRYPTO.matcher(joined).find()) {
            found.add("weak-crypto");
        }
        if (SQL_CONCATENATION.matcher(joined).find()) {
            found.add("sql-concatenation");
        }
        return found;
    }

    /**
     * File/line evidence: every business-rule line and
     * every security-pattern line, cited with its source file, 1-based
     * line number and verbatim excerpt (capped at 20 entries).
     */
    static List<Map<String, String>> extractEvidence(List<LegacyCodeSample> code) {
        List<Map<String, String>> evidence = new ArrayList<>();
        for (LegacyCodeSample sample : code) {
            List<String> lines = sample.getContent().lines().toList();
            for (int i = 0; i < lines.size(); i++) {
                String trimmed = lines.get(i).trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                boolean isRule = RULE_LINE.matcher(trimmed).find();
                boolean isSecurity = HARDCODED_PASSWORD.matcher(trimmed).find()
                        || WEAK_CRYPTO.matcher(trimmed).find()
                        || SQL_CONCATENATION.matcher(trimmed).find();
                if (isRule || isSecurity) {
                    String excerpt = trimmed.length() > 200
                            ? trimmed.substring(0, 200) : trimmed;
                    evidence.add(Map.of("file", sample.getFileName(),
                            "line", String.valueOf(i + 1), "excerpt", excerpt));
                    if (evidence.size() >= 20) {
                        return evidence;
                    }
                }
            }
        }
        return evidence;
    }

    /** Resolves an application name (case-insensitive) or fails with 404. */
    public ApplicationSummary resolve(String applicationName) {
        return inventoryService.listApplications().stream()
                .filter(a -> a.name().equalsIgnoreCase(applicationName.trim()))
                .findFirst()
                .orElseThrow(() -> new NoSuchElementException(
                        "Application not found: " + applicationName));
    }

    private List<String> extractRules(List<LegacyCodeSample> code) {
        LinkedHashSet<String> rules = new LinkedHashSet<>();
        for (LegacyCodeSample sample : code) {
            for (String line : sample.getContent().lines().toList()) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty() && RULE_LINE.matcher(trimmed).find()) {
                    rules.add(trimmed);
                }
            }
        }
        return rules.stream().limit(10).toList();
    }

    private List<String> extractDependencies(String joined, String selfName) {
        LinkedHashSet<String> found = new LinkedHashSet<>();
        for (String system : KNOWN_SYSTEMS) {
            if (!system.equalsIgnoreCase(selfName)
                    && joined.toUpperCase().contains(system.toUpperCase())) {
                found.add(system);
            }
        }
        Matcher call = COBOL_CALL.matcher(joined);
        while (call.find()) {
            found.add(call.group(1));
        }
        return List.copyOf(found);
    }

    private String toJson(AnalysisResult analysis) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("languages", analysis.languages());
        map.put("totalLines", analysis.totalLines());
        map.put("sampleCount", analysis.sampleCount());
        map.put("patterns", analysis.patterns());
        map.put("businessRules", analysis.businessRules());
        map.put("dependencies", analysis.dependencies());
        map.put("complexityScore", analysis.complexityScore());
        map.put("complexityExplanation", analysis.complexityExplanation());
        map.put("riskFlags", analysis.riskFlags());
        map.put("hasSamples", analysis.hasSamples());
        map.put("dependencyGraph", analysis.dependencyGraph());
        map.put("evidence", analysis.evidence());
        try {
            return objectMapper.writeValueAsString(map);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialise analysis findings", ex);
        }
    }
}
