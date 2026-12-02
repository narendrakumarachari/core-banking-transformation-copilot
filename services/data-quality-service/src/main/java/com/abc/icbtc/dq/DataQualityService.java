package com.abc.icbtc.dq;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

/**
 * Profiling, dry-run migration with reconciliation, dual-run comparison and
 * lineage over the legacy staging dataset (gaps C and D "coexistence").
 */
@Service
public class DataQualityService {

    private static final Logger log = LoggerFactory.getLogger(DataQualityService.class);
    private static final DateTimeFormatter YMD = DateTimeFormatter.ofPattern("uuuuMMdd")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final LocalDate AS_OF = LocalDate.of(2026, 11, 28);
    private static final Set<String> ISO_CURRENCIES = Set.of("USD", "EUR", "GBP", "CHF", "JPY", "CAD");
    private static final Map<String, String> STATUS = Map.of("A", "ACTIVE", "D", "DORMANT", "C", "CLOSED");

    private final JdbcTemplate jdbc;
    private final ObjectProvider<KafkaTemplate<String, String>> kafka;
    private final ObjectMapper objectMapper;
    private volatile Map<String, Object> lastProfile;

    public DataQualityService(JdbcTemplate jdbc, ObjectProvider<KafkaTemplate<String, String>> kafka,
                              ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.objectMapper = objectMapper;
    }

    public record Issue(String id, String table, String column, String rule, String severity, long count,
                        double pct, List<String> sampleKeys, String recommendation) {
    }

    // ------------------------------------------------------------ profiling

    public Map<String, Object> profile(boolean publish) {
        List<Map<String, Object>> customers = jdbc.queryForList("SELECT * FROM legacy_customer");
        List<Map<String, Object>> accounts = jdbc.queryForList("SELECT * FROM legacy_account");
        Set<String> custIds = new HashSet<>();
        customers.forEach(c -> custIds.add(str(c, "cust_id")));
        List<Issue> issues = new ArrayList<>();

        issues.add(issue("DQ-C1", "legacy_customer", "cust_name", "Name is null or blank", "HIGH", customers,
                c -> blank(str(c, "cust_name")), "cust_id", "Quarantine; request the name from the branch record."));
        issues.add(issue("DQ-C2", "legacy_customer", "cust_dob", "Date of birth is not a valid past date", "HIGH",
                customers, c -> parseDate(str(c, "cust_dob")) == null
                        || parseDate(str(c, "cust_dob")).isAfter(AS_OF), "cust_id",
                "Quarantine; KYC needs a valid date of birth."));
        issues.add(issue("DQ-C3", "legacy_customer", "cust_email", "E-mail is malformed", "MEDIUM", customers,
                c -> !String.valueOf(str(c, "cust_email")).matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$"), "cust_id",
                "Migrate with email flagged unverified; trigger re-verification."));
        issues.add(issue("DQ-C4", "legacy_customer", "cust_status", "Unknown status code (not A/D/C)", "HIGH",
                customers, c -> !STATUS.containsKey(str(c, "cust_status")), "cust_id",
                "Quarantine; agree the code meaning with operations before mapping."));
        Map<String, List<String>> byNameDob = new HashMap<>();
        for (Map<String, Object> c : customers) {
            if (!blank(str(c, "cust_name"))) {
                byNameDob.computeIfAbsent(str(c, "cust_name") + "|" + str(c, "cust_dob"), k -> new ArrayList<>())
                        .add(str(c, "cust_id"));
            }
        }
        List<String> dupKeys = new ArrayList<>();
        byNameDob.values().stream().filter(v -> v.size() > 1).forEach(v -> dupKeys.addAll(v.subList(1, v.size())));
        issues.add(new Issue("DQ-C5", "legacy_customer", "cust_name+cust_dob", "Probable duplicate customer",
                "HIGH", dupKeys.size(), pct(dupKeys.size(), customers.size()), dupKeys.stream().limit(5).toList(),
                "Merge review: keep one golden record, re-point accounts."));

        issues.add(issue("DQ-A1", "legacy_account", "cust_id", "Orphan account (customer does not exist)",
                "CRITICAL", accounts, a -> !custIds.contains(str(a, "cust_id")), "acct_no",
                "Block migration of these accounts until an owner is identified."));
        issues.add(issue("DQ-A2", "legacy_account", "acct_curr", "Invalid ISO 4217 currency code", "HIGH",
                accounts, a -> !ISO_CURRENCIES.contains(str(a, "acct_curr")), "acct_no",
                "Map known variants (usd, US$) via lookup; quarantine the rest."));
        issues.add(issue("DQ-A3", "legacy_account", "acct_bal", "Negative balance on a savings account", "CRITICAL",
                accounts, a -> "SA".equals(str(a, "acct_type")) && num(a, "acct_bal") < 0, "acct_no",
                "Savings cannot be overdrawn: investigate postings before migration."));
        issues.add(issue("DQ-A4", "legacy_account", "open_dt", "Open date is not a valid past date", "MEDIUM",
                accounts, a -> parseDate(str(a, "open_dt")) == null || parseDate(str(a, "open_dt")).isAfter(AS_OF),
                "acct_no", "Default to the first posting date after review."));
        issues.add(issue("DQ-A5", "legacy_account", "acct_status", "Unknown status code (not A/D/C)", "HIGH",
                accounts, a -> !STATUS.containsKey(str(a, "acct_status")), "acct_no",
                "Quarantine; confirm the meaning of code with operations."));

        Map<String, Object> columns = new LinkedHashMap<>();
        columns.put("legacy_customer", columnStats(customers));
        columns.put("legacy_account", columnStats(accounts));
        long critical = issues.stream().filter(i -> "CRITICAL".equals(i.severity()) && i.count() > 0).count();
        long affected = issues.stream().mapToLong(Issue::count).sum();
        String headline = issues.stream().filter(i -> i.count() > 0).count() + " issue types across "
                + (customers.size() + accounts.size()) + " legacy rows (" + affected + " findings, " + critical
                + " critical type(s)).";
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("profiledAt", Instant.now().toString());
        result.put("rows", Map.of("legacy_customer", customers.size(), "legacy_account", accounts.size()));
        result.put("headline", headline);
        result.put("criticalIssues", critical);
        result.put("issues", issues);
        result.put("columns", columns);
        lastProfile = result;
        if (publish) {
            publish("DQ_PROFILE_COMPLETED", Map.of("headline", headline, "criticalIssues", critical,
                    "findings", affected));
        }
        return result;
    }

    public Map<String, Object> summary() {
        Map<String, Object> p = lastProfile == null ? profile(false) : lastProfile;
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("headline", p.get("headline"));
        out.put("criticalIssues", p.get("criticalIssues"));
        out.put("rows", p.get("rows"));
        @SuppressWarnings("unchecked")
        List<Issue> issues = (List<Issue>) p.get("issues");
        out.put("topIssues", issues.stream().filter(i -> i.count() > 0)
                .sorted((a, b) -> Long.compare(b.count(), a.count())).limit(5)
                .map(i -> Map.of("id", i.id(), "rule", i.rule(), "count", i.count(), "severity", i.severity()))
                .toList());
        return out;
    }

    // ------------------------------------------------------ dry-run migration

    public Map<String, Object> dryRun() {
        List<Map<String, Object>> accounts = jdbc.queryForList("SELECT * FROM legacy_account");
        Set<String> custIds = new HashSet<>(jdbc.queryForList("SELECT cust_id FROM legacy_customer", String.class));
        long migrated = 0;
        Map<String, Integer> quarantineReasons = new TreeMap<>();
        Map<String, BigDecimal> sourceTotals = new TreeMap<>();
        Map<String, BigDecimal> targetTotals = new TreeMap<>();
        Map<String, BigDecimal> quarantinedTotals = new TreeMap<>();
        for (Map<String, Object> a : accounts) {
            String rawCurr = str(a, "acct_curr");
            BigDecimal amount = BigDecimal.valueOf(num(a, "acct_bal")).movePointLeft(2);   // cents -> decimal
            String ccyKey = rawCurr == null || rawCurr.isBlank() ? "(blank)" : rawCurr;
            sourceTotals.merge(ccyKey, amount, BigDecimal::add);
            String reason = null;
            String curr = rawCurr == null ? "" : rawCurr.trim().toUpperCase().replace("US$", "USD");
            if (!custIds.contains(str(a, "cust_id"))) {
                reason = "orphan account";
            } else if (!ISO_CURRENCIES.contains(curr)) {
                reason = "invalid currency";
            } else if (!STATUS.containsKey(str(a, "acct_status"))) {
                reason = "unknown status code";
            } else if ("SA".equals(str(a, "acct_type")) && amount.signum() < 0) {
                reason = "negative savings balance";
            } else if (parseDate(str(a, "open_dt")) == null) {
                reason = "invalid open date";
            }
            if (reason == null) {
                migrated++;
                targetTotals.merge(ccyKey, amount, BigDecimal::add);
            } else {
                quarantineReasons.merge(reason, 1, Integer::sum);
                quarantinedTotals.merge(ccyKey, amount, BigDecimal::add);
            }
        }
        long quarantined = quarantineReasons.values().stream().mapToLong(Integer::longValue).sum();
        List<Map<String, Object>> controlTotals = new ArrayList<>();
        boolean sumsBalance = true;
        for (String ccy : sourceTotals.keySet()) {
            BigDecimal src = sourceTotals.get(ccy);
            BigDecimal tgt = targetTotals.getOrDefault(ccy, BigDecimal.ZERO);
            BigDecimal q = quarantinedTotals.getOrDefault(ccy, BigDecimal.ZERO);
            BigDecimal unexplained = src.subtract(tgt).subtract(q);
            sumsBalance &= unexplained.signum() == 0;
            controlTotals.add(Map.of("currency", ccy, "sourceTotal", src, "migratedTotal", tgt,
                    "quarantinedTotal", q, "unexplainedDifference", unexplained));
        }
        boolean countsBalance = accounts.size() == migrated + quarantined;
        boolean balanced = countsBalance && sumsBalance;
        String runId = UUID.randomUUID().toString().substring(0, 8);
        String headline = "Dry-run " + runId + ": " + migrated + " of " + accounts.size() + " accounts migrated, "
                + quarantined + " quarantined; counts " + (countsBalance ? "reconcile" : "DO NOT reconcile")
                + ", control totals " + (sumsBalance ? "reconcile" : "DO NOT reconcile") + ".";
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("runId", runId);
        result.put("sourceCount", accounts.size());
        result.put("migratedCount", migrated);
        result.put("quarantinedCount", quarantined);
        result.put("quarantineReasons", quarantineReasons);
        result.put("controlTotals", controlTotals);
        result.put("countsBalance", countsBalance);
        result.put("sumsBalance", sumsBalance);
        result.put("balanced", balanced);
        result.put("headline", headline);
        result.put("note", "Quarantined rows explain every difference: nothing is dropped silently. Cut-over "
                + "requires the quarantine to be resolved and approved.");
        publish("RECONCILIATION_COMPLETED", Map.of("runId", runId, "balanced", balanced, "headline", headline));
        return result;
    }

    // --------------------------------------------------------------- dual-run

    /**
     * Runs the legacy and the modern interest calculation side by side for one
     * month. Legacy: daily accrual truncated to whole cents (as the COBOL
     * program did). Modern: accrue at 6 decimals and round half-even once at
     * posting (Interest Accrual and Posting Rules). Every difference is listed.
     */
    public Map<String, Object> dualRun(int days) {
        List<Map<String, Object>> accounts = jdbc.queryForList("SELECT * FROM legacy_account WHERE acct_type = 'SA' "
                + "AND acct_bal > 0 AND acct_status = 'A' ORDER BY acct_no");
        int mismatched = 0;
        BigDecimal legacyTotal = BigDecimal.ZERO;
        BigDecimal modernTotal = BigDecimal.ZERO;
        List<Map<String, Object>> samples = new ArrayList<>();
        for (Map<String, Object> a : accounts) {
            BigDecimal balance = BigDecimal.valueOf(num(a, "acct_bal")).movePointLeft(2);
            BigDecimal rate = BigDecimal.valueOf(num(a, "int_rate_bp")).movePointLeft(4);
            BigDecimal daily = balance.multiply(rate).divide(BigDecimal.valueOf(365), 10, RoundingMode.HALF_EVEN);
            BigDecimal legacy = daily.setScale(2, RoundingMode.DOWN).multiply(BigDecimal.valueOf(days));
            BigDecimal modern = daily.multiply(BigDecimal.valueOf(days)).setScale(2, RoundingMode.HALF_EVEN);
            legacyTotal = legacyTotal.add(legacy);
            modernTotal = modernTotal.add(modern);
            if (legacy.compareTo(modern) != 0) {
                mismatched++;
                if (samples.size() < 10) {
                    samples.add(Map.of("account", str(a, "acct_no"), "balance", balance, "legacyInterest", legacy,
                            "modernInterest", modern, "difference", modern.subtract(legacy)));
                }
            }
        }
        BigDecimal diff = modernTotal.subtract(legacyTotal);
        boolean balanced = mismatched == 0;
        String headline = "Dual-run over " + days + " days: " + mismatched + " of " + accounts.size()
                + " savings accounts differ; legacy truncation under-pays customers by " + diff + " in total.";
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("days", days);
        result.put("accountsCompared", accounts.size());
        result.put("mismatchedAccounts", mismatched);
        result.put("legacyInterestTotal", legacyTotal);
        result.put("modernInterestTotal", modernTotal);
        result.put("totalDifference", diff);
        result.put("balanced", balanced);
        result.put("samples", samples);
        result.put("headline", headline);
        result.put("decision", balanced ? "Outputs match: eligible for cut-over approval."
                : "Explained difference (legacy truncation defect). Requires business sign-off and customer "
                + "remediation decision before cut-over.");
        publish("DUAL_RUN_COMPLETED", Map.of("balanced", balanced, "headline", headline));
        return result;
    }

    // ---------------------------------------------------------------- lineage

    public List<Map<String, String>> lineage() {
        String[][] rows = {
                {"legacy_customer.cust_id", "DIRECT_COPY", "Customer.customerNumber"},
                {"legacy_customer.cust_name", "SPLIT on first space", "Customer.firstName + Customer.lastName"},
                {"legacy_customer.cust_dob", "YYYYMMDD -> ISO date (strict)", "Customer.dateOfBirth"},
                {"legacy_customer.cust_email", "DIRECT_COPY + format check", "Customer.email"},
                {"legacy_customer.cust_status", "LOOKUP A/D/C -> ACTIVE/DORMANT/CLOSED", "Customer.status"},
                {"legacy_account.acct_no", "DIRECT_COPY", "Account.accountNumber"},
                {"legacy_account.cust_id", "FK lookup (orphans quarantined)", "Account.customerNumber"},
                {"legacy_account.acct_bal", "integer cents / 100", "Account.balance"},
                {"legacy_account.acct_curr", "LOOKUP to ISO 4217 (US$/usd -> USD)", "Account.currency"},
                {"legacy_account.acct_status", "LOOKUP A/D/C", "Account.status"},
                {"legacy_account.open_dt", "YYYYMMDD -> ISO date (strict)", "Account.openedOn"},
                {"legacy_account.int_rate_bp", "basis points / 100 -> percent", "Product.interestRatePct"}};
        List<Map<String, String>> out = new ArrayList<>();
        for (String[] r : rows) {
            out.add(Map.of("source", r[0], "transformation", r[1], "target", r[2],
                    "controls", "Profiling rule + dry-run reconciliation"));
        }
        return out;
    }

    // ---------------------------------------------------------------- helpers

    private void publish(String type, Map<String, Object> payload) {
        KafkaTemplate<String, String> template = kafka.getIfAvailable();
        if (template == null) {
            return;
        }
        try {
            // A unique eventId header lets consumers de-duplicate redeliveries without
            // dropping a genuinely new event whose payload happens to match an earlier one.
            org.apache.kafka.clients.producer.ProducerRecord<String, String> record =
                    new org.apache.kafka.clients.producer.ProducerRecord<>("icbtc-events", type,
                            objectMapper.writeValueAsString(payload));
            record.headers().add("eventId", java.util.UUID.randomUUID().toString()
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            template.send(record);
        } catch (Exception ex) {
            log.warn("Could not publish {} ({})", type, ex.getClass().getSimpleName());
        }
    }

    interface RowTest {
        boolean test(Map<String, Object> row);
    }

    private static Issue issue(String id, String table, String column, String rule, String severity,
                               List<Map<String, Object>> rows, RowTest test, String keyColumn,
                               String recommendation) {
        List<String> keys = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            if (test.test(row)) {
                keys.add(str(row, keyColumn));
            }
        }
        return new Issue(id, table, column, rule, severity, keys.size(), pct(keys.size(), rows.size()),
                keys.stream().limit(5).toList(), recommendation);
    }

    private static Map<String, Object> columnStats(List<Map<String, Object>> rows) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (rows.isEmpty()) {
            return out;
        }
        for (String col : rows.get(0).keySet()) {
            long nulls = rows.stream().filter(r -> r.get(col) == null || String.valueOf(r.get(col)).isBlank()).count();
            long distinct = rows.stream().map(r -> String.valueOf(r.get(col))).distinct().count();
            out.put(col.toLowerCase(), Map.of("nullPct", pct(nulls, rows.size()), "distinct", distinct));
        }
        return out;
    }

    private static double pct(long a, long b) {
        return b == 0 ? 0 : Math.round(a * 10000.0 / b) / 100.0;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    /** Column lookup that tolerates H2 (upper-case) and PostgreSQL (lower-case) column names. */
    private static String str(Map<String, Object> row, String col) {
        Object v = row.containsKey(col) ? row.get(col) : row.get(col.toUpperCase());
        return v == null ? null : String.valueOf(v);
    }

    private static long num(Map<String, Object> row, String col) {
        Object v = row.containsKey(col) ? row.get(col) : row.get(col.toUpperCase());
        return v == null ? 0 : ((Number) v).longValue();
    }

    private static LocalDate parseDate(String s) {
        if (s == null || !s.matches("\\d{8}")) {
            return null;
        }
        try {
            return LocalDate.parse(s, YMD);
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
