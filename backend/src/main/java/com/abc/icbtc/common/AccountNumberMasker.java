package com.abc.icbtc.common;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Masks bank account numbers wherever they would otherwise leak into
 * logs or audit records.
 *
 * <p>ABC Bank account numbers have the form {@code SAV-100001},
 * {@code CUR-100002}, {@code FD-100006} — a short alphabetic prefix, a
 * dash, and digits. Masking keeps only the last four characters, e.g.
 * {@code SAV-100001} becomes {@code ***0001}.
 *
 * <p>Full account numbers stay visible where the authenticated user
 * legitimately views them — the banking pages and API responses
 * ({@code AccountResponse}, {@code TransactionResponse},
 * {@code LoanResponse}) are NOT masked. Only log lines, audit details
 * and exception messages go through this class.
 */
public final class AccountNumberMasker {

    /**
     * An account number embedded in free text: 2–4 letters, a dash, then
     * at least 4 digits. Deliberately generic over the prefix so future
     * account types are covered; the dash-plus-digits shape is what
     * distinguishes an account number from an amount or a date.
     */
    private static final Pattern ACCOUNT_NUMBER_IN_TEXT =
            Pattern.compile("\\b([A-Z]{2,4})-(\\d{4,})\\b");

    private AccountNumberMasker() {
        // Utility class.
    }

    /**
     * Masks a single account number, keeping only its last four
     * characters: {@code SAV-100001} → {@code ***0001}. Short values
     * (four characters or fewer) are fully masked; {@code null} stays
     * {@code null}.
     */
    public static String mask(String accountNumber) {
        if (accountNumber == null) {
            return null;
        }
        if (accountNumber.length() <= 4) {
            return "****";
        }
        return "***" + accountNumber.substring(accountNumber.length() - 4);
    }

    /**
     * Masks every account number occurring in free text (log lines, audit
     * details, exception messages). Text without an account number is
     * returned unchanged. Masking is idempotent: an already-masked value
     * such as {@code ***0001} contains no letter-dash-digits pattern and
     * passes through untouched.
     */
    public static String maskInText(String text) {
        if (text == null) {
            return null;
        }
        Matcher matcher = ACCOUNT_NUMBER_IN_TEXT.matcher(text);
        StringBuffer masked = new StringBuffer();
        while (matcher.find()) {
            String digits = matcher.group(2);
            matcher.appendReplacement(masked,
                    Matcher.quoteReplacement("***" + digits.substring(digits.length() - 4)));
        }
        matcher.appendTail(masked);
        return masked.toString();
    }
}
