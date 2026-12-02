package com.abc.icbtc.service.ai;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Redacts personal data before any text leaves the platform for an external
 * LLM. Applied to the question, the retrieved sources and every
 * structured-completion prompt in {@code GeminiLlmProvider}.
 *
 * <p>Detected and replaced with a typed placeholder (e.g. {@code [EMAIL]}):
 * e-mail addresses, payment card numbers (Luhn-checked), IBANs, US SSNs,
 * phone numbers, ABC Bank account numbers ({@code ACC-12345} style, the same
 * pattern {@code AccountNumberMasker} masks in the audit log) and long bare
 * digit runs that look like account numbers.
 *
 * <p>Known limitation (documented in the security architecture): free-text
 * personal names are not detected; the knowledge base and demo data are
 * synthetic, and a production deployment would add an NER-based detector.
 */
public final class PiiRedactor {

    private record Rule(String label, Pattern pattern, Predicate<String> accept) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule("EMAIL", Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+"), s -> true),
            new Rule("IBAN", Pattern.compile("\\b[A-Z]{2}\\d{2}(?: ?[A-Z0-9]{4}){3,7}(?: ?[A-Z0-9]{1,3})?\\b"),
                    s -> s.replace(" ", "").length() >= 15),
            new Rule("CARD", Pattern.compile("\\b(?:\\d[ -]?){12,18}\\d\\b"), PiiRedactor::luhnValid),
            new Rule("SSN", Pattern.compile("\\b\\d{3}-\\d{2}-\\d{4}\\b"), s -> true),
            new Rule("PHONE", Pattern.compile("(?<![\\w-])(?:\\+\\d{1,3}[ .-]?)?\\(?\\d{3}\\)?[ .-]\\d{3}[ .-]\\d{4}\\b"),
                    s -> true),
            new Rule("ACCOUNT", Pattern.compile("\\b[A-Z]{2,4}-\\d{4,}\\b"), s -> true),
            new Rule("ACCOUNT", Pattern.compile("\\b\\d{10,12}\\b"), s -> true));

    private PiiRedactor() {
    }

    /** Result of a redaction: the safe text and how many items of each type were removed. */
    public record Result(String text, Map<String, Integer> counts) {
        public int total() {
            return counts.values().stream().mapToInt(Integer::intValue).sum();
        }
    }

    /** Redacts and returns only the safe text. */
    public static String redact(String text) {
        return redactWithCounts(text).text();
    }

    public static Result redactWithCounts(String text) {
        if (text == null || text.isEmpty()) {
            return new Result(text == null ? "" : text, Map.of());
        }
        Map<String, Integer> counts = new LinkedHashMap<>();
        String out = text;
        for (Rule rule : RULES) {
            Matcher m = rule.pattern().matcher(out);
            StringBuilder sb = new StringBuilder();
            while (m.find()) {
                String hit = m.group();
                if (rule.accept().test(hit)) {
                    counts.merge(rule.label(), 1, Integer::sum);
                    m.appendReplacement(sb, Matcher.quoteReplacement("[" + rule.label() + "]"));
                } else {
                    m.appendReplacement(sb, Matcher.quoteReplacement(hit));
                }
            }
            m.appendTail(sb);
            out = sb.toString();
        }
        return new Result(out, counts);
    }

    static boolean luhnValid(String raw) {
        String digits = raw.replaceAll("[ -]", "");
        if (digits.length() < 13 || digits.length() > 19) {
            return false;
        }
        int sum = 0;
        boolean dbl = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int d = digits.charAt(i) - '0';
            if (dbl) {
                d *= 2;
                if (d > 9) {
                    d -= 9;
                }
            }
            sum += d;
            dbl = !dbl;
        }
        return sum % 10 == 0;
    }
}
