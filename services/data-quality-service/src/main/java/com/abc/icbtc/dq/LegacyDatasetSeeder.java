package com.abc.icbtc.dq;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Seeds the synthetic legacy staging dataset (deterministic, seed 42):
 * {@code legacy_customer} (5,000 rows) and {@code legacy_account} (8,000
 * rows), in legacy formats (amounts in integer cents, dates as YYYYMMDD
 * strings, one-letter status codes) and with planted defects a migration must
 * catch: blank names, invalid and future dates of birth, malformed e-mails,
 * unknown status codes, duplicate customers, orphan accounts, invalid currency
 * codes, negative savings balances and invalid open dates. All data is
 * fictional. Idempotent: skipped when the tables already have rows.
 */
@Component
public class LegacyDatasetSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(LegacyDatasetSeeder.class);
    private static final DateTimeFormatter YMD = DateTimeFormatter.BASIC_ISO_DATE;
    private static final String[] FIRST = {"Ada", "Grace", "Alan", "Linus", "Margaret", "Dennis", "Barbara", "Ken",
            "Frances", "Edsger", "Radia", "Tim", "Hedy", "John", "Katherine", "Donald", "Mary", "Niklaus"};
    private static final String[] LAST = {"Lovelace", "Hopper", "Turing", "Torvalds", "Hamilton", "Ritchie", "Liskov",
            "Thompson", "Allen", "Dijkstra", "Perlman", "Lee", "Lamarr", "Backus", "Johnson", "Knuth", "Jackson", "Wirth"};

    private final JdbcTemplate jdbc;
    private final int customers;
    private final int accounts;

    public LegacyDatasetSeeder(JdbcTemplate jdbc, @Value("${icbtc.dq.customers:5000}") int customers,
                               @Value("${icbtc.dq.accounts:8000}") int accounts) {
        this.jdbc = jdbc;
        this.customers = customers;
        this.accounts = accounts;
    }

    @Override
    public void run(String... args) {
        jdbc.execute("CREATE TABLE IF NOT EXISTS legacy_customer (cust_id VARCHAR(12) PRIMARY KEY, "
                + "cust_name VARCHAR(80), cust_dob VARCHAR(8), cust_email VARCHAR(120), cust_status VARCHAR(1), "
                + "branch_cd VARCHAR(4))");
        jdbc.execute("CREATE TABLE IF NOT EXISTS legacy_account (acct_no VARCHAR(14) PRIMARY KEY, "
                + "cust_id VARCHAR(12), acct_type VARCHAR(2), acct_bal BIGINT, acct_curr VARCHAR(4), "
                + "acct_status VARCHAR(1), open_dt VARCHAR(8), int_rate_bp INTEGER)");
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM legacy_customer", Integer.class);
        if (existing != null && existing > 0) {
            log.info("Legacy dataset already present ({} customers)", existing);
            return;
        }
        Random r = new Random(42);
        List<Object[]> custRows = new ArrayList<>();
        List<String> custIds = new ArrayList<>();
        LocalDate today = LocalDate.of(2026, 11, 28);
        for (int i = 1; i <= customers; i++) {
            String id = String.format("C%09d", i);
            String name = FIRST[r.nextInt(FIRST.length)] + " " + LAST[r.nextInt(LAST.length)];
            String dob = today.minusYears(18 + r.nextInt(62)).minusDays(r.nextInt(365)).format(YMD);
            String email = name.toLowerCase().replace(' ', '.') + i + "@example.com";
            String status = new String[]{"A", "A", "A", "A", "D", "C"}[r.nextInt(6)];
            double p = r.nextDouble();
            if (p < 0.015) {
                name = r.nextBoolean() ? null : "   ";
            } else if (p < 0.035) {
                dob = new String[]{"20231345", "00000000", "19990230", today.plusYears(2).format(YMD)}[r.nextInt(4)];
            } else if (p < 0.065) {
                email = new String[]{"no-at-sign.example.com", "user@", "@example.com", "two@@example.com"}[r.nextInt(4)];
            } else if (p < 0.075) {
                status = r.nextBoolean() ? "X" : "Z";
            }
            custRows.add(new Object[]{id, name, dob, email, status, String.format("%04d", 1 + r.nextInt(40))});
            custIds.add(id);
        }
        // Duplicate customers: same name and date of birth under a new id (1.2%).
        int dups = (int) Math.round(customers * 0.012);
        for (int d = 0; d < dups; d++) {
            Object[] src = custRows.get(r.nextInt(customers));
            String id = String.format("C%09d", customers + d + 1);
            custRows.add(new Object[]{id, src[1], src[2], "dup" + d + "@example.com", "A", src[5]});
            custIds.add(id);
        }
        jdbc.batchUpdate("INSERT INTO legacy_customer VALUES (?,?,?,?,?,?)", custRows);

        List<Object[]> acctRows = new ArrayList<>();
        String[] types = {"SA", "SA", "CA", "CA", "TD"};
        String[] currencies = {"USD", "USD", "USD", "EUR", "GBP"};
        for (int i = 1; i <= accounts; i++) {
            String acct = String.format("ACC-%08d", i);
            String cust = custIds.get(r.nextInt(customers));
            String type = types[r.nextInt(types.length)];
            long bal = (long) (r.nextDouble() * 2_500_000) + 100;      // cents
            String curr = currencies[r.nextInt(currencies.length)];
            String status = new String[]{"A", "A", "A", "D", "C"}[r.nextInt(5)];
            String open = today.minusDays(30 + r.nextInt(7000)).format(YMD);
            int rateBp = "SA".equals(type) ? 325 : "TD".equals(type) ? 450 : 0;
            double p = r.nextDouble();
            if (p < 0.010) {
                cust = String.format("C%09d", 900_000_000 + i);              // orphan
            } else if (p < 0.025) {
                curr = new String[]{"US$", "", "XXX", "usd"}[r.nextInt(4)];
            } else if (p < 0.033 && "SA".equals(type)) {
                bal = -bal / 10;                                            // negative savings balance
            } else if (p < 0.043) {
                open = new String[]{"20211301", "", "99999999"}[r.nextInt(3)];
            } else if (p < 0.048) {
                status = "Q";
            }
            acctRows.add(new Object[]{acct, cust, type, bal, curr, status, open, rateBp});
        }
        jdbc.batchUpdate("INSERT INTO legacy_account VALUES (?,?,?,?,?,?,?,?)", acctRows);
        log.info("Seeded legacy dataset: {} customers ({} duplicates), {} accounts", custRows.size(), dups,
                acctRows.size());
    }
}
