package com.abc.icbtc.service;

import com.abc.icbtc.repository.LegacyCodeSampleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Seeds synthetic legacy code samples for the Legacy Code Analysis Agent.
 * All code is original synthetic code written for ABC Bank's fictional
 * legacy estate — it illustrates the patterns the agent detects (COBOL,
 * batch jobs, SOAP, hardcoded business rules). Seeds only when empty.
 * Internet Banking deliberately has no samples, so the agent's
 * "no code samples available" path is exercised.
 */
@Component
@Order(4)
public class LegacyCodeSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(LegacyCodeSeeder.class);

    private final LegacyCodeSampleRepository samples;

    public LegacyCodeSeeder(LegacyCodeSampleRepository samples) {
        this.samples = samples;
    }

    @Override
    public void run(String... args) {
        if (samples.count() > 0) {
            log.info("Legacy code samples already exist, skipping seed");
            return;
        }
        seed("Savings Account", "Java", "SavingsInterestService.java", SAVINGS_INTEREST);
        seed("Savings Account", "Java", "SavingsAccountDao.java", SAVINGS_DAO);
        seed("Payment Engine", "COBOL", "PAY-SETTLE.cbl", PAY_SETTLE);
        seed("Payment Engine", "COBOL", "PAY-BATCH.cbl", PAY_BATCH);
        seed("Payment Engine", "Java", "SoapPaymentAdapter.java", SOAP_ADAPTER);
        seed("Loan Management", "Java", "LoanApprovalService.java", LOAN_APPROVAL);
        seed("Loan Management", "Java", "BatchInterestJob.java", LOAN_BATCH_JOB);
        seed("Customer Onboarding", "Java", "KycVerificationService.java", KYC_SERVICE);
        seed("Batch Processing", "Java", "NightlyReconciliationJob.java", BATCH_JOB);
        seed("Core Ledger", "COBOL", "LED-POST.cbl", LED_POST);
        seed("Core Ledger", "COBOL", "LED-CLOSE.cbl", LED_CLOSE);
        seed("ATM Switch", "Java", "AtmTransactionSwitch.java", ATM_SWITCH);
        log.info("Seeded 12 legacy code samples across 7 applications");
    }

    private void seed(String app, String language, String file, String content) {
        samples.save(new com.abc.icbtc.domain.LegacyCodeSample(app, language, file, content));
    }

    private static final String SAVINGS_INTEREST = """
            package com.abc.savings;

            import java.math.BigDecimal;

            /**
             * Monthly interest posting for savings accounts.
             * Posts the calculated interest to the Core Ledger nightly.
             */
            public class SavingsInterestService {

                private static final BigDecimal INTEREST_RATE = new BigDecimal("0.0325");
                private static final BigDecimal MONTHLY_FEE = new BigDecimal("5.00");
                private static final BigDecimal MINIMUM_BALANCE = new BigDecimal("1000.00");
                private static final BigDecimal FEE_WAIVER_LIMIT = new BigDecimal("5000.00");

                public BigDecimal calculateMonthlyInterest(BigDecimal balance) {
                    if (balance.compareTo(MINIMUM_BALANCE) < 0) {
                        return BigDecimal.ZERO;
                    }
                    return balance.multiply(INTEREST_RATE)
                            .divide(new BigDecimal("12"), 2, BigDecimal.ROUND_HALF_UP);
                }

                public BigDecimal monthlyFee(BigDecimal balance) {
                    if (balance.compareTo(FEE_WAIVER_LIMIT) >= 0) {
                        return BigDecimal.ZERO;
                    }
                    return MONTHLY_FEE;
                }
            }
            """;

    private static final String SAVINGS_DAO = """
            package com.abc.savings;

            import java.math.BigDecimal;
            import java.sql.Connection;
            import java.sql.PreparedStatement;
            import java.sql.ResultSet;
            import javax.sql.DataSource;

            /** Direct JDBC access to the savings account tables. */
            public class SavingsAccountDao {

                private final DataSource dataSource;

                public SavingsAccountDao(DataSource dataSource) {
                    this.dataSource = dataSource;
                }

                public BigDecimal findBalance(String accountNumber) throws Exception {
                    String sql = "SELECT BALANCE FROM CUST_ACCT WHERE ACCT_NO = ?";
                    try (Connection conn = dataSource.getConnection();
                         PreparedStatement stmt = conn.prepareStatement(sql)) {
                        stmt.setString(1, accountNumber);
                        try (ResultSet rs = stmt.executeQuery()) {
                            return rs.next() ? rs.getBigDecimal("BALANCE") : BigDecimal.ZERO;
                        }
                    }
                }
            }
            """;

    private static final String PAY_SETTLE = """
                   IDENTIFICATION DIVISION.
                   PROGRAM-ID. PAY-SETTLE.
            *      Settles one payment transaction.
            *      Calls the legacy SOAP payment gateway and the Core Ledger.
                   ENVIRONMENT DIVISION.
                   DATA DIVISION.
                   WORKING-STORAGE SECTION.
                   01  TXN-AMOUNT        PIC 9(9)V99 VALUE 0.
                   01  TXN-FEE-RATE      PIC 9V999 VALUE 0.015.
                   01  TRANSACTION-LIMIT PIC 9(9)V99 VALUE 10000.00.
                   01  LATE-FEE          PIC 9(5)V99 VALUE 25.00.
                   PROCEDURE DIVISION.
                   MAIN-PARA.
                       IF TXN-AMOUNT > TRANSACTION-LIMIT
                           PERFORM FLAG-FOR-REVIEW
                       END-IF.
                       EXEC SQL
                           SELECT BALANCE INTO :WS-BALANCE
                           FROM CUST_ACCT WHERE ACCT_NO = :WS-ACCT
                       END-EXEC.
                       CALL 'PAY-GATEWAY' USING TXN-AMOUNT.
                       CALL 'CORE-LEDGER' USING TXN-AMOUNT.
                       STOP RUN.
                   FLAG-FOR-REVIEW.
                       CALL 'FRAUD-DETECTION' USING TXN-AMOUNT.
            """;

    private static final String PAY_BATCH = """
                   IDENTIFICATION DIVISION.
                   PROGRAM-ID. PAY-BATCH.
            *      Nightly BATCH settlement run for the Payment Engine.
            *      Reads the flat file of queued payments and settles each one.
                   ENVIRONMENT DIVISION.
                   INPUT-OUTPUT SECTION.
                   FILE-CONTROL.
                       SELECT PAY-FILE ASSIGN TO 'PAYQ.DAT'.
                   DATA DIVISION.
                   FILE SECTION.
                   FD  PAY-FILE.
                   01  BATCH-RECORD      PIC X(200).
                   WORKING-STORAGE SECTION.
                   01  EOF-FLAG          PIC X VALUE 'N'.
                   01  SETTLED-COUNT     PIC 9(7) VALUE 0.
                   PROCEDURE DIVISION.
                   MAIN-PARA.
                       OPEN INPUT PAY-FILE.
                       PERFORM UNTIL EOF-FLAG = 'Y'
                           READ PAY-FILE INTO BATCH-RECORD
                               AT END MOVE 'Y' TO EOF-FLAG
                           END-READ
                           PERFORM SETTLE-ONE
                       END-PERFORM.
                       CLOSE PAY-FILE.
                       STOP RUN.
                   SETTLE-ONE.
                       EXEC SQL
                           INSERT INTO PAY_HIST (TXN_ID, AMOUNT)
                           VALUES (:WS-TXN-ID, :WS-AMOUNT)
                       END-EXEC.
                       ADD 1 TO SETTLED-COUNT.
            """;

    private static final String SOAP_ADAPTER = """
            package com.abc.payments;

            import java.net.URL;
            import javax.xml.soap.MessageFactory;
            import javax.xml.soap.SOAPConnection;
            import javax.xml.soap.SOAPConnectionFactory;
            import javax.xml.soap.SOAPMessage;

            /**
             * Adapter for the legacy SOAP payment gateway (WSDL:
             * http://gateway.abcbank.internal/PaymentService?wsdl).
             * New channels must not use this adapter — see the Payment Engine
             * modernization plan.
             */
            public class SoapPaymentAdapter {

                private static final String SOAP_ACTION = "urn:abcbank:SubmitPayment";
                private static final String GATEWAY_URL =
                        "http://gateway.abcbank.internal/PaymentService";

                public String submitPayment(String payloadXml) throws Exception {
                    SOAPConnectionFactory factory = SOAPConnectionFactory.newInstance();
                    SOAPConnection connection = factory.createConnection();
                    MessageFactory messageFactory = MessageFactory.newInstance();
                    SOAPMessage request = messageFactory.createMessage();
                    request.getMimeHeaders().addHeader("SOAPAction", SOAP_ACTION);
                    SOAPMessage response = connection.call(request, new URL(GATEWAY_URL));
                    return response.getSOAPBody().getTextContent();
                }
            }
            """;

    private static final String LOAN_APPROVAL = """
            package com.abc.lending;

            import java.math.BigDecimal;

            /** Loan approval rules for personal and auto loans. */
            public class LoanApprovalService {

                private static final BigDecimal BASE_RATE = new BigDecimal("0.0875");
                private static final BigDecimal MAX_LOAN_AMOUNT = new BigDecimal("250000.00");
                private static final BigDecimal PENALTY_RATE = new BigDecimal("0.02");
                private static final int MIN_CREDIT_SCORE = 620;
                private static final BigDecimal LATE_FEE = new BigDecimal("35.00");

                public boolean approve(BigDecimal amount, int creditScore) {
                    if (creditScore < MIN_CREDIT_SCORE) {
                        return false;
                    }
                    return amount.compareTo(MAX_LOAN_AMOUNT) <= 0;
                }

                public BigDecimal monthlyRate(BigDecimal amount) {
                    BigDecimal rate = BASE_RATE;
                    if (amount.compareTo(new BigDecimal("100000.00")) > 0) {
                        rate = rate.subtract(new BigDecimal("0.005"));
                    }
                    return rate;
                }

                public BigDecimal latePenalty(BigDecimal instalment) {
                    return instalment.multiply(PENALTY_RATE).add(LATE_FEE);
                }
            }
            """;

    private static final String LOAN_BATCH_JOB = """
            package com.abc.lending;

            import org.springframework.scheduling.annotation.Scheduled;
            import org.springframework.stereotype.Component;

            /**
             * Nightly BATCH job: accrues interest on all active loans and
             * writes the results to the Core Ledger staging table.
             */
            @Component
            public class BatchInterestJob {

                private final LoanInterestService interestService;

                public BatchInterestJob(LoanInterestService interestService) {
                    this.interestService = interestService;
                }

                @Scheduled(cron = "0 30 1 * * *")
                public void accrueDailyInterest() {
                    interestService.accrueForAllActiveLoans();
                }
            }
            """;

    private static final String KYC_SERVICE = """
            package com.abc.onboarding;

            /**
             * KYC verification for new customers. Calls the KYC Service and
             * the Credit Bureau; results feed Customer Onboarding.
             */
            public class KycVerificationService {

                private static final int DOCUMENT_THRESHOLD = 2;
                private static final int HIGH_RISK_SCORE = 80;

                private final KycServiceClient kycService;
                private final CreditBureauClient creditBureau;

                public KycVerificationService(KycServiceClient kycService,
                                              CreditBureauClient creditBureau) {
                    this.kycService = kycService;
                    this.creditBureau = creditBureau;
                }

                public boolean verify(String customerId, int documentsProvided, int riskScore) {
                    if (documentsProvided < DOCUMENT_THRESHOLD) {
                        return false;
                    }
                    if (riskScore >= HIGH_RISK_SCORE) {
                        return kycService.manualReview(customerId);
                    }
                    return creditBureau.check(customerId);
                }
            }
            """;

    private static final String BATCH_JOB = """
            package com.abc.operations;

            import org.springframework.scheduling.annotation.Scheduled;
            import org.springframework.stereotype.Component;

            /**
             * Nightly BATCH reconciliation between the Core Ledger and the
             * General Ledger. Runs inside the 22:00-04:00 batch window.
             */
            @Component
            public class NightlyReconciliationJob {

                private final ReconciliationService reconciliationService;

                public NightlyReconciliationJob(ReconciliationService reconciliationService) {
                    this.reconciliationService = reconciliationService;
                }

                @Scheduled(cron = "0 0 23 * * *")
                public void reconcile() {
                    reconciliationService.reconcileCoreLedgerToGeneralLedger();
                }
            }
            """;

    private static final String LED_POST = """
                   IDENTIFICATION DIVISION.
                   PROGRAM-ID. LED-POST.
            *      Posts journal entries to the General Ledger.
                   ENVIRONMENT DIVISION.
                   DATA DIVISION.
                   WORKING-STORAGE SECTION.
                   01  JOURNAL-AMOUNT    PIC 9(11)V99 VALUE 0.
                   01  DAILY-LIMIT       PIC 9(11)V99 VALUE 5000000.00.
                   01  INTEREST-RATE     PIC 9V9999 VALUE 0.0325.
                   PROCEDURE DIVISION.
                   MAIN-PARA.
                       IF JOURNAL-AMOUNT > DAILY-LIMIT
                           PERFORM FLAG-ENTRY
                       END-IF.
                       EXEC SQL
                           INSERT INTO GL_JOURNAL (AMOUNT, POST_DATE)
                           VALUES (:JOURNAL-AMOUNT, CURRENT_DATE)
                       END-EXEC.
                       CALL 'GENERAL-LEDGER' USING JOURNAL-AMOUNT.
                       CALL 'SWIFT' USING JOURNAL-AMOUNT.
                       STOP RUN.
                   FLAG-ENTRY.
                       DISPLAY 'JOURNAL ENTRY EXCEEDS DAILY LIMIT'.
            """;

    private static final String LED_CLOSE = """
                   IDENTIFICATION DIVISION.
                   PROGRAM-ID. LED-CLOSE.
            *      Nightly BATCH close for the Core Ledger.
            *      Computes daily interest and writes the flat file for the
            *      General Ledger import.
                   ENVIRONMENT DIVISION.
                   DATA DIVISION.
                   WORKING-STORAGE SECTION.
                   01  ACCT-BALANCE      PIC 9(11)V99 VALUE 0.
                   01  DAILY-INTEREST    PIC 9(9)V99 VALUE 0.
                   01  INTEREST-RATE     PIC 9V9999 VALUE 0.0325.
                   01  PENALTY-RATE      PIC 9V99 VALUE 0.02.
                   PROCEDURE DIVISION.
                   MAIN-PARA.
                       PERFORM UNTIL ACCT-BALANCE = 0
                           COMPUTE DAILY-INTEREST =
                               ACCT-BALANCE * INTEREST-RATE / 365
                           PERFORM WRITE-GL-RECORD
                       END-PERFORM.
                       CALL 'CARD-NETWORK' USING ACCT-BALANCE.
                       STOP RUN.
                   WRITE-GL-RECORD.
                       EXEC SQL
                           INSERT INTO GL_DAILY (BALANCE, INTEREST)
                           VALUES (:ACCT-BALANCE, :DAILY-INTEREST)
                       END-EXEC.
            """;

    private static final String ATM_SWITCH = """
            package com.abc.channels;

            /**
             * Routes ATM transactions to the Core Ledger. Simple request
             * routing — no business rules live in this class.
             */
            public class AtmTransactionSwitch {

                private final CoreLedgerClient coreLedger;

                public AtmTransactionSwitch(CoreLedgerClient coreLedger) {
                    this.coreLedger = coreLedger;
                }

                public String route(String cardNumber, String transactionType, long amountCents) {
                    return coreLedger.post(cardNumber, transactionType, amountCents);
                }
            }
            """;
}
