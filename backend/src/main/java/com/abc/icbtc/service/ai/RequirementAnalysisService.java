package com.abc.icbtc.service.ai;

import com.abc.icbtc.domain.ApiPlan;
import com.abc.icbtc.domain.RequirementAnalysis;
import com.abc.icbtc.repository.ApiPlanRepository;
import com.abc.icbtc.repository.RequirementAnalysisRepository;
import com.abc.icbtc.service.ApplicationInventoryService;
import com.abc.icbtc.service.AuditService;
import com.abc.icbtc.service.PromptInjectionScreen;
import com.abc.icbtc.service.RetrievalService;
import com.abc.icbtc.service.llm.RetrievedChunk;
import com.abc.icbtc.web.dto.ApplicationSummary;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Requirement -> impact analysis (gaps B and A9). Paste a business
 * requirement and get the affected systems, data entities and APIs, the
 * cross-domain knock-on effects, the regulatory considerations, gaps (missing
 * requirements) and contradictions, each backed by evidence.
 *
 * <p>When a real LLM is configured, it reads the requirement, the retrieved
 * knowledge-base passages, the application inventory and the target data model
 * and proposes the impact. Its output is then validated deterministically:
 * systems must exist in the inventory, entities in the data model, cited
 * documents among the retrieved passages; anything else is dropped and
 * reported. Without an LLM (or if the call fails) the rule engine below
 * produces the analysis and it is labelled rule-generated.
 */
@Service
public class RequirementAnalysisService {

    public static final String PROMPT = "requirement-impact";
    public static final String PROMPT_VERSION = "v1";
    public static final String RULE_SET = "requirement-rules@v1";

    private final RequirementAnalysisRepository repository;
    private final ApplicationInventoryService inventory;
    private final ApiPlanRepository apiPlans;
    private final RetrievalService retrieval;
    private final AiReasoner reasoner;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public RequirementAnalysisService(RequirementAnalysisRepository repository,
                                      ApplicationInventoryService inventory,
                                      ApiPlanRepository apiPlans,
                                      RetrievalService retrieval,
                                      AiReasoner reasoner,
                                      AuditService auditService,
                                      ObjectMapper objectMapper) {
        this.repository = repository;
        this.inventory = inventory;
        this.apiPlans = apiPlans;
        this.retrieval = retrieval;
        this.reasoner = reasoner;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    // ---------------------------------------------------------------- DTOs

    public record AffectedSystem(String name, String domain, String riskLevel, String reason) {
    }

    public record AffectedEntity(String entity, String reason) {
    }

    public record AffectedApi(String method, String path, String application, String status, String reason) {
    }

    public record CrossDomainImpact(String fromDomain, String toDomain, String impact) {
    }

    public record RegulatoryItem(String id, String name, List<String> obligations, List<String> platformControls) {
    }

    public record Evidence(Long documentId, String documentTitle, String excerpt, double score) {
    }

    public record Impact(String summary, List<String> clauses, List<AffectedSystem> affectedSystems,
                         List<AffectedEntity> affectedEntities, List<AffectedApi> affectedApis,
                         List<CrossDomainImpact> crossDomainImpacts, List<RegulatoryItem> regulations,
                         List<String> gaps, List<String> contradictions, List<Evidence> evidence,
                         List<String> validationNotes, AiReasoner.Provenance provenance,
                         String regulatoryDisclaimer) {
        public String primaryApplication() {
            return affectedSystems.isEmpty() ? null : affectedSystems.get(0).name();
        }
    }

    public record AnalysisView(Long id, String title, String requirementText, String status,
                               String createdBy, String createdAt, Impact impact) {
    }

    /** Shape the LLM is asked to return (prompts/requirement-impact-*.st). */
    public record LlmImpact(String summary, List<LlmNamed> affectedSystems, List<LlmNamed> affectedEntities,
                            List<LlmNamed> affectedApis, List<String> gaps, List<String> contradictions,
                            List<String> citedDocuments) {
    }

    public record LlmNamed(String name, String reason) {
    }

    // ---------------------------------------------------------- operations

    @Transactional
    public AnalysisView analyze(String title, String requirementText, String username) {
        if (requirementText == null || requirementText.isBlank()) {
            throw new IllegalArgumentException("Requirement text is required");
        }
        if (requirementText.length() > 8000) {
            throw new IllegalArgumentException("Requirement text is limited to 8,000 characters");
        }
        PromptInjectionScreen.findMatch(requirementText).ifPresent(m -> {
            throw new IllegalArgumentException("The requirement contains an instruction that tries to "
                    + "override the assistant (matched: '" + m + "'). Please rephrase it.");
        });
        Impact impact = computeImpact(requirementText);
        String safeTitle = title == null || title.isBlank() ? deriveTitle(requirementText) : title.trim();
        RequirementAnalysis entity = new RequirementAnalysis(
                safeTitle.length() > 200 ? safeTitle.substring(0, 200) : safeTitle, requirementText, username);
        entity.setApplicationName(impact.primaryApplication());
        entity.setGeneratedBy(impact.provenance().generatedBy());
        entity.setModel(impact.provenance().model());
        entity.setPromptVersion(impact.provenance().version());
        entity.setResultJson(toJson(impact));
        RequirementAnalysis saved = repository.save(entity);
        auditService.record(username, "REQUIREMENT_ANALYZED",
                "Requirement analysis " + saved.getId() + " - " + impact.provenance().label());
        return view(saved);
    }

    @Transactional(readOnly = true)
    public AnalysisView get(Long id) {
        return view(repository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Requirement analysis " + id + " not found")));
    }

    @Transactional(readOnly = true)
    public List<AnalysisView> recent() {
        return repository.findTop50ByOrderByCreatedAtDesc().stream().map(this::view).toList();
    }

    /** Pure analysis (no persistence) - used by the copilot and the evaluation harness. */
    public Impact computeImpact(String text) {
        List<RetrievedChunk> chunks = retrieval.retrieve(text);
        List<ApplicationSummary> apps = inventory.listApplications();
        List<String> clauses = clauses(text);
        List<RegulatoryItem> regulations = RegulatoryCatalog.triggeredBy(text).stream()
                .map(r -> new RegulatoryItem(r.id(), r.name(), r.obligations(), r.platformControls()))
                .toList();
        List<Evidence> evidence = chunks.stream().limit(5)
                .map(c -> new Evidence(c.documentId(), c.documentTitle(), c.excerpt(), c.score()))
                .toList();

        var ai = reasoner.reason(PROMPT, PROMPT_VERSION, Map.of(
                "requirement", text,
                "sources", sourcesBlock(chunks),
                "applications", apps.stream().map(a -> a.name() + " (" + a.domain() + ")")
                        .collect(Collectors.joining(", ")),
                "entities", String.join(", ", BankingLexicon.targetEntities())), LlmImpact.class);
        if (ai.isPresent()) {
            return fromLlm(ai.get().value(), ai.get().provenance(), text, clauses, apps, chunks,
                    regulations, evidence);
        }
        return fromRules(text, clauses, apps, regulations, evidence);
    }

    // -------------------------------------------------------- LLM + checks

    private Impact fromLlm(LlmImpact llm, AiReasoner.Provenance provenance, String text, List<String> clauses,
                           List<ApplicationSummary> apps, List<RetrievedChunk> chunks,
                           List<RegulatoryItem> regulations, List<Evidence> evidence) {
        List<String> notes = new ArrayList<>();
        Map<String, ApplicationSummary> byName = apps.stream()
                .collect(Collectors.toMap(a -> a.name().toLowerCase(Locale.ROOT), a -> a, (a, b) -> a,
                        LinkedHashMap::new));
        List<AffectedSystem> systems = new ArrayList<>();
        for (LlmNamed n : nullSafe(llm.affectedSystems())) {
            ApplicationSummary app = n.name() == null ? null : byName.get(n.name().trim().toLowerCase(Locale.ROOT));
            if (app == null) {
                notes.add("Dropped system '" + n.name() + "': not in the application inventory.");
            } else if (systems.stream().noneMatch(s -> s.name().equals(app.name()))) {
                systems.add(new AffectedSystem(app.name(), app.domain(), app.riskLevel(), n.reason()));
            }
        }
        Set<String> knownEntities = BankingLexicon.targetEntities();
        List<AffectedEntity> entities = new ArrayList<>();
        for (LlmNamed n : nullSafe(llm.affectedEntities())) {
            String match = knownEntities.stream().filter(e -> e.equalsIgnoreCase(String.valueOf(n.name()).trim()))
                    .findFirst().orElse(null);
            if (match == null) {
                notes.add("Dropped entity '" + n.name() + "': not in the target data model.");
            } else if (entities.stream().noneMatch(e -> e.entity().equals(match))) {
                entities.add(new AffectedEntity(match, n.reason()));
            }
        }
        List<AffectedApi> apis = new ArrayList<>(existingApis(systems));
        for (LlmNamed n : nullSafe(llm.affectedApis())) {
            if (n.name() != null && apis.stream().noneMatch(a -> n.name().contains(a.path()))) {
                apis.add(new AffectedApi("", n.name(), "", "PROPOSED", n.reason()
                        + " (proposed by the model - not yet in the API plan)"));
            }
        }
        Set<String> retrievedTitles = chunks.stream().map(RetrievedChunk::documentTitle)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        for (String cited : nullSafe(llm.citedDocuments())) {
            if (retrievedTitles.stream().noneMatch(t -> t.equalsIgnoreCase(cited))) {
                notes.add("Removed citation '" + cited + "': it was not among the retrieved sources.");
            }
        }
        if (systems.isEmpty()) {
            notes.add("The model named no inventory system; the rule engine's system match was used.");
            systems.addAll(ruleSystems(text, apps));
        }
        return new Impact(llm.summary(), clauses, systems, entities, apis, crossDomain(systems), regulations,
                nullSafe(llm.gaps()), nullSafe(llm.contradictions()), evidence, notes, provenance,
                RegulatoryCatalog.DISCLAIMER);
    }

    // ------------------------------------------------------------ rules

    private Impact fromRules(String text, List<String> clauses, List<ApplicationSummary> apps,
                             List<RegulatoryItem> regulations, List<Evidence> evidence) {
        List<AffectedSystem> systems = ruleSystems(text, apps);
        List<AffectedEntity> entities = ruleEntities(text);
        List<AffectedApi> apis = existingApis(systems);
        List<String> gaps = ruleGaps(text, entities);
        List<String> contradictions = ruleContradictions(text);
        String summary = "Requirement touches " + systems.size() + " system(s) ("
                + systems.stream().map(AffectedSystem::name).collect(Collectors.joining(", "))
                + "), " + entities.size() + " data entit" + (entities.size() == 1 ? "y" : "ies") + ", "
                + regulations.size() + " regulatory consideration(s); " + gaps.size() + " gap(s) and "
                + contradictions.size() + " contradiction(s) found.";
        return new Impact(summary, clauses, systems, entities, apis, crossDomain(systems), regulations, gaps,
                contradictions, evidence, List.of(), AiReasoner.Provenance.rules(RULE_SET),
                RegulatoryCatalog.DISCLAIMER);
    }

    /** Concept -> inventory domain(s) the requirement wording points at. */
    private static final Map<String, List<String>> CONCEPT_DOMAINS = Map.ofEntries(
            Map.entry("payment", List.of("Payments")), Map.entry("failure", List.of()),
            Map.entry("loan", List.of("Lending")), Map.entry("kyc", List.of("Customer")),
            // "customer" alone is too generic (every requirement mentions customers): only KYC/onboarding wording
            // points at the Customer Onboarding system.
            Map.entry("customer", List.of()), Map.entry("account", List.of("Accounts")),
            Map.entry("deposit", List.of("Accounts")), Map.entry("interest", List.of("Accounts")),
            Map.entry("overdraft", List.of("Accounts")), Map.entry("balance", List.of("Accounts")),
            Map.entry("batch", List.of("Operations")), Map.entry("statement", List.of("Operations", "Channels")),
            Map.entry("card", List.of("Channels")), Map.entry("notification", List.of("Channels")));

    List<AffectedSystem> ruleSystems(String text, List<ApplicationSummary> apps) {
        String lower = text.toLowerCase(Locale.ROOT);
        Map<String, String> reasons = new LinkedHashMap<>();
        for (ApplicationSummary app : apps) {
            if (lower.contains(app.name().toLowerCase(Locale.ROOT))) {
                reasons.put(app.name(), "Named explicitly in the requirement.");
            }
        }
        Map<String, Integer> conceptHits = new LinkedHashMap<>();
        for (String word : lower.split("[^a-z0-9-]+")) {
            String concept = BankingLexicon.conceptOf(word);
            if (concept != null) {
                conceptHits.merge(concept, 1, Integer::sum);
            }
        }
        if (lower.contains("online") || lower.contains("mobile") || lower.contains("internet")
                || lower.contains("app ") || lower.contains("channel")) {
            conceptHits.merge("channel", 1, Integer::sum);
        }
        for (ApplicationSummary app : apps) {
            if (reasons.containsKey(app.name())) {
                continue;
            }
            List<String> hits = new ArrayList<>();
            conceptHits.forEach((concept, n) -> {
                List<String> domains = "channel".equals(concept) ? List.of("Channels")
                        : CONCEPT_DOMAINS.getOrDefault(concept, List.of());
                if (domains.contains(app.domain())) {
                    hits.add(concept);
                }
            });
            if (!hits.isEmpty()) {
                if ("ATM Switch".equals(app.name()) && !lower.contains("atm") && !lower.contains("card")) {
                    continue;
                }
                reasons.put(app.name(), "Requirement wording about " + String.join(", ", hits)
                        + " maps to the " + app.domain() + " domain.");
            }
        }
        List<AffectedSystem> out = new ArrayList<>();
        reasons.forEach((name, reason) -> apps.stream().filter(a -> a.name().equals(name)).findFirst()
                .ifPresent(a -> out.add(new AffectedSystem(a.name(), a.domain(), a.riskLevel(), reason))));
        return out;
    }

    static List<AffectedEntity> ruleEntities(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        Map<String, List<String>> hits = new LinkedHashMap<>();
        BankingLexicon.ENTITY_TERMS.forEach((term, entity) -> {
            if (Pattern.compile("\\b" + term).matcher(lower).find()) {
                hits.computeIfAbsent(entity, k -> new ArrayList<>()).add(term);
            }
        });
        return hits.entrySet().stream()
                .map(e -> new AffectedEntity(e.getKey(), "Mentions: " + String.join(", ", e.getValue())))
                .toList();
    }

    private List<AffectedApi> existingApis(List<AffectedSystem> systems) {
        List<AffectedApi> out = new ArrayList<>();
        for (AffectedSystem s : systems) {
            for (ApiPlan p : apiPlans.findByApplicationName(s.name(), Pageable.ofSize(5))) {
                out.add(new AffectedApi(p.getHttpMethod(), p.getRestPath(), s.name(), p.getStatus().name(),
                        "Existing planned API of " + s.name() + " (" + p.getLegacyInterface() + ")."));
            }
        }
        return out;
    }

    /** Explicit cross-product dependency model (accounts <-> payments <-> lending...). */
    static final List<CrossDomainImpact> DEPENDENCIES = List.of(
            new CrossDomainImpact("Accounts", "Payments", "Payments debit and credit accounts; balance and overdraft "
                    + "checks run before a payment is accepted."),
            new CrossDomainImpact("Payments", "Accounts", "Every settled payment posts a transaction and changes the "
                    + "account balance used for interest accrual."),
            new CrossDomainImpact("Lending", "Accounts", "Loan disbursements credit, and repayments debit, a "
                    + "settlement account."),
            new CrossDomainImpact("Accounts", "Lending", "Arrears and repayment collection depend on account balances."),
            new CrossDomainImpact("Customer", "Accounts", "KYC status gates account opening; customer data changes "
                    + "propagate to account holders."),
            new CrossDomainImpact("Customer", "Lending", "Loan origination requires verified KYC and affordability data."),
            new CrossDomainImpact("Operations", "Accounts", "The nightly batch accrues interest and posts fees to accounts."),
            new CrossDomainImpact("Operations", "Payments", "The nightly batch settles and reconciles the day's payments."),
            new CrossDomainImpact("Channels", "Payments", "Internet banking and ATMs initiate payments and withdrawals."),
            new CrossDomainImpact("Accounts", "Channels", "Balances, statements and notifications are shown in the channels."));

    static List<CrossDomainImpact> crossDomain(List<AffectedSystem> systems) {
        Set<String> domains = systems.stream().map(AffectedSystem::domain)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return DEPENDENCIES.stream().filter(d -> domains.contains(d.fromDomain())).toList();
    }

    private static final Pattern NUMBER = Pattern.compile("\\d+(?:\\.\\d+)?\\s*(%|percent|days?|hours?|minutes?|"
            + "usd|eur|gbp|\\$|months?)?", Pattern.CASE_INSENSITIVE);

    static List<String> ruleGaps(String text, List<AffectedEntity> entities) {
        String lower = text.toLowerCase(Locale.ROOT);
        List<String> gaps = new ArrayList<>();
        if (!lower.contains("acceptance") && !lower.contains("given ") && !lower.contains("criteria")) {
            gaps.add("No acceptance criteria: state how the change will be verified (e.g. Given/When/Then).");
        }
        for (String term : List.of("limit", "fee", "rate", "threshold", "charge", "cap")) {
            if (Pattern.compile("\\b" + term).matcher(lower).find() && !NUMBER.matcher(lower).find()) {
                gaps.add("Mentions a " + term + " but gives no value or unit.");
            }
        }
        if (!lower.matches("(?s).*\\b(fail|error|reject|declin|timeout|exception|retry)\\w*.*")) {
            gaps.add("No error or failure handling is specified (what happens when the operation fails?).");
        }
        boolean customerFacing = lower.matches("(?s).*\\b(customer|client|fee|rate|charge|overdraft)\\w*.*");
        if (customerFacing && !lower.matches("(?s).*\\b(notif|inform|communicat|message|email|sms|alert)\\w*.*")) {
            gaps.add("Customer-facing change without a customer communication / notification requirement.");
        }
        if (!lower.matches("(?s).*\\b(effective|from \\d|go-live|rollout|cutover|by \\d|deadline|date)\\w*.*")) {
            gaps.add("No effective date, rollout or cut-over approach is stated.");
        }
        boolean moneyMovement = entities.stream().anyMatch(e -> e.entity().equals("Transaction")
                || e.entity().equals("Account") || e.entity().equals("Loan"));
        if (moneyMovement && !lower.matches("(?s).*\\b(audit|log|trace|record)\\w*.*")) {
            gaps.add("Changes money movement or balances but has no audit / traceability requirement.");
        }
        if (entities.stream().anyMatch(e -> e.entity().equals("Customer"))
                && !lower.matches("(?s).*\\b(retention|retain|delete|erasure|privacy|consent|gdpr)\\w*.*")) {
            gaps.add("Touches customer personal data but says nothing about retention, consent or privacy.");
        }
        if (!lower.matches("(?s).*\\b(within|seconds?|latency|performance|throughput|sla|response time)\\b.*")) {
            gaps.add("No non-functional requirement (performance, availability or volume) is given.");
        }
        return gaps;
    }

    static List<String> ruleContradictions(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        List<String> clauses = clauses(text);
        for (int i = 0; i < clauses.size(); i++) {
            for (int j = i + 1; j < clauses.size(); j++) {
                String a = clauses.get(i).toLowerCase(Locale.ROOT);
                String b = clauses.get(j).toLowerCase(Locale.ROOT);
                boolean aNeg = a.matches(".*\\b(must not|shall not|never|cannot|no longer)\\b.*");
                boolean bNeg = b.matches(".*\\b(must not|shall not|never|cannot|no longer)\\b.*");
                if (aNeg != bNeg && sharedSubject(a, b)) {
                    out.add("Possible conflict: \"" + clauses.get(i) + "\" vs \"" + clauses.get(j) + "\"");
                }
            }
        }
        Map<String, Set<String>> valuesByUnit = new LinkedHashMap<>();
        Matcher m = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(%|percent)").matcher(lower);
        while (m.find()) {
            valuesByUnit.computeIfAbsent("percent", k -> new LinkedHashSet<>()).add(m.group(1));
        }
        if (valuesByUnit.getOrDefault("percent", Set.of()).size() > 1 && lower.contains("rate")
                && !lower.contains("tier") && !lower.contains("band")) {
            out.add("Several different percentages are given for a rate without tiers or bands: "
                    + valuesByUnit.get("percent") + ".");
        }
        if (lower.contains("real-time") && lower.matches("(?s).*\\b(nightly|end of day|batch)\\b.*")) {
            out.add("Asks for real-time processing but also refers to nightly / batch processing.");
        }
        if (lower.matches("(?s).*\\bno (fee|charge)s?\\b.*") && lower.matches("(?s).*\\b(fee|charge) of\\b.*")) {
            out.add("States both 'no fee' and a specific fee amount.");
        }
        return out;
    }

    private static boolean sharedSubject(String a, String b) {
        Set<String> wa = significant(a);
        Set<String> wb = significant(b);
        wa.retainAll(wb);
        return wa.size() >= 2;
    }

    private static Set<String> significant(String s) {
        Set<String> out = new LinkedHashSet<>();
        for (String w : s.split("[^a-z]+")) {
            if (w.length() > 4 && !Set.of("must", "shall", "should", "never", "cannot", "where", "which", "their",
                    "there", "these", "would", "could").contains(w)) {
                out.add(w);
            }
        }
        return out;
    }

    static List<String> clauses(String text) {
        List<String> out = new ArrayList<>();
        for (String s : text.split("(?<=[.!?;])\\s+|\\n+")) {
            String t = s.trim().replaceAll("^[-*\\d.)\\s]+", "");
            if (t.length() > 12) {
                out.add(t);
            }
        }
        return out;
    }

    private static String deriveTitle(String text) {
        String first = text.trim().split("[.\\n]")[0];
        return first.length() > 80 ? first.substring(0, 77) + "..." : first;
    }

    private static String sourcesBlock(List<RetrievedChunk> chunks) {
        StringBuilder sb = new StringBuilder();
        for (RetrievedChunk c : chunks) {
            String content = c.content();
            sb.append("[").append(c.documentTitle()).append("] ")
                    .append(content.length() > 1500 ? content.substring(0, 1500) : content).append("\n\n");
        }
        return sb.length() == 0 ? "(no matching documents)" : sb.toString();
    }

    private static <T> List<T> nullSafe(List<T> list) {
        return list == null ? List.of() : list.stream().filter(java.util.Objects::nonNull).toList();
    }

    private AnalysisView view(RequirementAnalysis r) {
        Impact impact = null;
        try {
            impact = r.getResultJson() == null ? null : objectMapper.readValue(r.getResultJson(), Impact.class);
        } catch (JsonProcessingException ex) {
            // Leave impact null: the stored JSON predates the current shape.
        }
        return new AnalysisView(r.getId(), r.getTitle(), r.getRequirementText(), r.getStatus().name(),
                r.getCreatedBy(), r.getCreatedAt().toString(), impact);
    }

    private String toJson(Object o) {
        try {
            return objectMapper.writeValueAsString(o);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialise analysis", ex);
        }
    }
}
