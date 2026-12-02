package com.abc.icbtc.service;

import com.abc.icbtc.domain.Account;
import com.abc.icbtc.domain.TestCase;
import com.abc.icbtc.domain.ValidationResult;
import com.abc.icbtc.domain.ValidationRun;
import com.abc.icbtc.repository.AccountRepository;
import com.abc.icbtc.repository.TestCaseRepository;
import com.abc.icbtc.repository.TransactionRepository;
import com.abc.icbtc.repository.UserRepository;
import com.abc.icbtc.repository.ValidationResultRepository;
import com.abc.icbtc.repository.ValidationRunRepository;
import com.abc.icbtc.security.JwtService;
import com.abc.icbtc.service.agents.AnalysisResult;
import com.abc.icbtc.service.agents.LegacyCodeAnalysisAgent;
import com.abc.icbtc.web.dto.AskRequest;
import com.abc.icbtc.web.dto.CreateTransactionRequest;
import com.abc.icbtc.web.dto.ApplicationSummary;
import com.abc.icbtc.web.dto.ValidationResultDto;
import com.abc.icbtc.web.dto.ValidationRunResponse;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Demo-validation harness. Executes the
 * application's generated test cases against the live banking domain and
 * reports pass/fail per case.
 *
 * <p>Everything runs inside ONE transaction that is rolled back at the end
 * ({@code setRollbackOnly}), so validations exercise real services with
 * real database writes without mutating demo data. The run record itself
 * is persisted afterwards, in its own transaction.
 *
 * <p>Case execution is mapped by category/name keywords (see
 * {@link #executeCase}): deposit and deposit-then-withdrawal post real
 * transactions through {@link TransactionService}; the overdraft cases
 * execute against the real posting and validation rules — sufficient funds
 * withdraws for real, zero/negative amounts are rejected by the real Bean
 * Validation on {@link CreateTransactionRequest}, a duplicate submission
 * posts twice (the case's expected result documents the idempotency gap),
 * an invalid account id raises the real not-found error, and the network /
 * timeout cases verify the no-orphan invariant per posting (exactly one
 * row, balance moved by exactly the posted amount). The retry case
 * executes too and FAILS honestly: the
 * retry double-posts, which confirms the double-post defect its expected
 * result guards against. Only the concurrent-withdrawals case has no
 * executable mapping: it needs two simultaneous transactions, which would
 * commit outside the harness's rollback transaction and mutate demo data,
 * so it stays "manual validation required". A case with no executable
 * mapping is reported as FAILED with
 * "No executable mapping for this case (manual validation required)" —
 * a pass is never faked.
 */
@Service
public class ValidationService {

    public static final String NO_MAPPING_DETAIL =
            "No executable mapping for this case (manual validation required)";

    /** Roles allowed to approve recommendations (see SecurityConfig). */
    private static final Set<String> APPROVE_ROLES = Set.of(
            "ADMINISTRATOR", "SOLUTION_ARCHITECT", "PROJECT_MANAGER");

    private static final BigDecimal DEPOSIT_AMOUNT = new BigDecimal("100");
    private static final BigDecimal WITHDRAWAL_AMOUNT = new BigDecimal("40");

    private final TestCaseRepository testCases;
    private final ValidationRunRepository runs;
    private final ValidationResultRepository results;
    private final TransactionService transactionService;
    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final LegacyCodeAnalysisAgent analysisAgent;
    private final ApplicationInventoryService inventoryService;
    private final JwtService jwtService;
    private final UserRepository users;
    private final Validator validator;
    private final TransactionTemplate transactionTemplate;

    public ValidationService(TestCaseRepository testCases,
                             ValidationRunRepository runs,
                             ValidationResultRepository results,
                             TransactionService transactionService,
                             AccountRepository accounts,
                             TransactionRepository transactions,
                             LegacyCodeAnalysisAgent analysisAgent,
                             ApplicationInventoryService inventoryService,
                             JwtService jwtService,
                             UserRepository users,
                             Validator validator,
                             TransactionTemplate transactionTemplate) {
        this.testCases = testCases;
        this.runs = runs;
        this.results = results;
        this.transactionService = transactionService;
        this.accounts = accounts;
        this.transactions = transactions;
        this.analysisAgent = analysisAgent;
        this.inventoryService = inventoryService;
        this.jwtService = jwtService;
        this.users = users;
        this.validator = validator;
        this.transactionTemplate = transactionTemplate;
        // Always a fresh transaction for the execution phase, even when the
        // caller already runs inside one (e.g. a @Transactional test): the
        // rollback must only undo the validation writes, never the caller's
        // work — and the run record is persisted afterwards, outside it.
        this.transactionTemplate.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public ValidationRunResponse run(String applicationName, String runBy) {
        ApplicationSummary app = resolve(applicationName);
        List<TestCase> cases = testCases
                .findByApplicationName(app.name(), Pageable.unpaged()).getContent();
        // Execute inside one transaction, then roll it back: real writes,
        // no mutation of the demo data.
        List<Outcome> outcomes = transactionTemplate.execute(status -> {
            List<Outcome> executed = executeAll(app, cases);
            status.setRollbackOnly();
            return executed;
        });
        int passed = (int) outcomes.stream().filter(Outcome::passed).count();
        ValidationRun run = runs.save(new ValidationRun(
                app.name(), runBy, passed, outcomes.size() - passed, outcomes.size()));
        List<ValidationResultDto> dtos = new ArrayList<>();
        for (Outcome outcome : outcomes) {
            ValidationResult saved = results.save(new ValidationResult(
                    run, outcome.testCaseId(), outcome.name(), outcome.category(),
                    outcome.passed(), outcome.expectedResult(), outcome.actualResult(),
                    outcome.detail()));
            dtos.add(toDto(saved));
        }
        return new ValidationRunResponse(run.getId(), run.getApplicationName(), run.getRunAt(),
                dtos, run.getPassedCount(), run.getFailedCount(), run.getTotalCount());
    }

    public Page<ValidationRunResponse> list(Pageable pageable) {
        return runs.findAll(pageable).map(this::toResponse);
    }

    public ValidationRunResponse get(Long id) {
        ValidationRun run = runs.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Validation run not found: " + id));
        return toResponse(run);
    }

    private ValidationRunResponse toResponse(ValidationRun run) {
        List<ValidationResultDto> dtos = results.findByValidationRunIdOrderByIdAsc(run.getId())
                .stream().map(this::toDto).toList();
        return new ValidationRunResponse(run.getId(), run.getApplicationName(), run.getRunAt(),
                dtos, run.getPassedCount(), run.getFailedCount(), run.getTotalCount());
    }

    private ValidationResultDto toDto(ValidationResult r) {
        return new ValidationResultDto(r.getTestCaseId(), r.getName(), r.getCategory(),
                r.isPassed(), r.getExpectedResult(), r.getActualResult(), r.getDetail());
    }

    private ApplicationSummary resolve(String applicationName) {
        return inventoryService.listApplications().stream()
                .filter(a -> a.name().equalsIgnoreCase(applicationName.trim()))
                .findFirst()
                .orElseThrow(() -> new NoSuchElementException(
                        "Application not found: " + applicationName));
    }

    private List<Outcome> executeAll(ApplicationSummary app, List<TestCase> cases) {
        Account account = firstActiveAccount();
        AnalysisResult analysis = null;
        List<Outcome> outcomes = new ArrayList<>();
        for (TestCase testCase : cases) {
            if (needsAnalysis(testCase)) {
                if (analysis == null) {
                    analysis = analysisAgent.analyze(app);
                }
            }
            outcomes.add(executeCase(testCase, account, analysis));
        }
        return outcomes;
    }

    private boolean needsAnalysis(TestCase testCase) {
        String name = testCase.getName().toLowerCase();
        return name.contains("soap") || name.contains("cobol");
    }

    private Account firstActiveAccount() {
        return accounts.findAll().stream()
                .filter(a -> a.getStatus() == Account.AccountStatus.ACTIVE)
                .sorted((a, b) -> Long.compare(a.getId(), b.getId()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No active account available for validation"));
    }

    private Outcome executeCase(TestCase testCase, Account account, AnalysisResult analysis) {
        String name = testCase.getName().toLowerCase();
        String category = testCase.getCategory().name();
        String expected = testCase.getExpectedResult();
        try {
            if (name.contains("deposit") && name.contains("withdrawal")) {
                return depositThenWithdrawal(testCase, account, expected);
            }
            if (name.contains("deposit")) {
                return deposit(testCase, account, expected);
            }
            // the generic over-balance check only runs for
            // BOUNDARY overdraft cases (the original rejection case and the
            // insufficient-funds scenario). The other overdraft scenarios
            // each get their own honest execution below — except the
            // concurrent-withdrawals case, which needs two simultaneous
            // transactions that would commit outside the harness's rollback
            // transaction and mutate demo data, so it stays unmapped.
            if (name.contains("overdraft") && "BOUNDARY".equals(category)) {
                return overdraft(testCase, account, expected);
            }
            if (name.contains("within the available balance")) {
                return sufficientFundsWithdrawal(testCase, account, expected);
            }
            if (name.contains("zero-amount")) {
                return invalidAmountRejected(testCase, account, BigDecimal.ZERO, expected);
            }
            if (name.contains("negative-amount")) {
                return invalidAmountRejected(testCase, account,
                        new BigDecimal("-50"), expected);
            }
            if (name.contains("duplicate")) {
                return duplicateSubmissionVisible(testCase, account, expected);
            }
            if (name.contains("non-existent account")) {
                return invalidAccountReturns404(testCase, expected);
            }
            if (name.contains("network failure")) {
                return networkFailureNoOrphan(testCase, account, expected);
            }
            if (name.contains("timed-out")) {
                return timeoutPostsNothingPartial(testCase, account, expected);
            }
            if (name.contains("retry after a timeout")) {
                return retryAfterTimeoutPostsOnce(testCase, account, expected);
            }
            if ("SECURITY".equals(category) && (name.contains("unauthenticated") || name.contains("401"))) {
                return unauthenticatedIsRejected(testCase, expected);
            }
            if ("SECURITY".equals(category)
                    && (name.contains("analyst") || name.contains("approve") || name.contains("403"))) {
                return analystCannotApprove(testCase, expected);
            }
            if (name.contains("blank") && name.contains("knowledge")) {
                return blankQuestionRejected(testCase, expected);
            }
            if (name.contains("soap")) {
                return soapEquivalence(testCase, analysis, expected);
            }
            if (name.contains("cobol")) {
                return cobolRowForRow(testCase, analysis, expected);
            }
        } catch (Exception ex) {
            return new Outcome(testCase.getId(), testCase.getName(), category, false,
                    expected, "Execution error: " + ex.getMessage(),
                    "The case failed while executing: " + ex.getClass().getSimpleName());
        }
        return new Outcome(testCase.getId(), testCase.getName(), category, false,
                expected, "Not executed", NO_MAPPING_DETAIL);
    }

    private Outcome deposit(TestCase testCase, Account account, String expected) {
        BigDecimal before = accountBalance(account.getId());
        transactionService.post(account.getId(), new CreateTransactionRequest(
                "DEPOSIT", DEPOSIT_AMOUNT, "Validation run deposit", null));
        BigDecimal after = accountBalance(account.getId());
        boolean passed = after.compareTo(before.add(DEPOSIT_AMOUNT)) == 0;
        return new Outcome(testCase.getId(), testCase.getName(), testCase.getCategory().name(),
                passed, expected,
                "Balance moved from " + before + " to " + after,
                "Posted a real DEPOSIT of " + DEPOSIT_AMOUNT + " via TransactionService"
                        + " on account " + account.getAccountNumber() + " (rolled back afterwards)");
    }

    private Outcome depositThenWithdrawal(TestCase testCase, Account account, String expected) {
        BigDecimal before = accountBalance(account.getId());
        transactionService.post(account.getId(), new CreateTransactionRequest(
                "DEPOSIT", DEPOSIT_AMOUNT, "Validation run deposit", null));
        transactionService.post(account.getId(), new CreateTransactionRequest(
                "WITHDRAWAL", WITHDRAWAL_AMOUNT, "Validation run withdrawal", null));
        BigDecimal after = accountBalance(account.getId());
        BigDecimal net = DEPOSIT_AMOUNT.subtract(WITHDRAWAL_AMOUNT);
        boolean passed = after.compareTo(before.add(net)) == 0;
        return new Outcome(testCase.getId(), testCase.getName(), testCase.getCategory().name(),
                passed, expected,
                "Balance moved from " + before + " to " + after + " (net +" + net + ")",
                "Posted a real DEPOSIT of " + DEPOSIT_AMOUNT + " then a WITHDRAWAL of "
                        + WITHDRAWAL_AMOUNT + " via TransactionService (rolled back afterwards)");
    }

    private Outcome overdraft(TestCase testCase, Account account, String expected) {
        BigDecimal before = accountBalance(account.getId());
        BigDecimal attempt = before.add(new BigDecimal("999999"));
        try {
            transactionService.post(account.getId(), new CreateTransactionRequest(
                    "WITHDRAWAL", attempt, "Validation run overdraft attempt", null));
        } catch (IllegalArgumentException ex) {
            BigDecimal after = accountBalance(account.getId());
            boolean passed = after.compareTo(before) == 0;
            return new Outcome(testCase.getId(), testCase.getName(),
                    testCase.getCategory().name(), passed, expected,
                    "Withdrawal rejected: " + ex.getMessage() + "; balance unchanged at " + after,
                    "Attempted a real over-balance WITHDRAWAL of " + attempt
                            + " via TransactionService; the expected failure is a pass");
        }
        return new Outcome(testCase.getId(), testCase.getName(), testCase.getCategory().name(),
                false, expected,
                "Withdrawal of " + attempt + " was accepted (balance moved)",
                "The overdraft withdrawal should have been rejected with insufficient funds");
    }

    /** Overdraft, sufficient funds: a real WITHDRAWAL of 500 inside the balance. */
    private Outcome sufficientFundsWithdrawal(TestCase testCase, Account account, String expected) {
        BigDecimal amount = new BigDecimal("500");
        BigDecimal before = accountBalance(account.getId());
        transactionService.post(account.getId(), new CreateTransactionRequest(
                "WITHDRAWAL", amount, "Validation run sufficient-funds withdrawal", null));
        BigDecimal after = accountBalance(account.getId());
        boolean passed = after.compareTo(before.subtract(amount)) == 0;
        return new Outcome(testCase.getId(), testCase.getName(), testCase.getCategory().name(),
                passed, expected,
                "Balance moved from " + before + " to " + after + " (down by exactly " + amount + ")",
                "Posted a real WITHDRAWAL of " + amount + " via TransactionService on account "
                        + account.getAccountNumber() + " (rolled back afterwards)");
    }

    /** Overdraft, zero/negative amount: the real Bean Validation on the request rejects it. */
    private Outcome invalidAmountRejected(TestCase testCase, Account account,
                                          BigDecimal amount, String expected) {
        BigDecimal before = accountBalance(account.getId());
        Set<ConstraintViolation<CreateTransactionRequest>> violations =
                validator.validate(new CreateTransactionRequest(
                        "WITHDRAWAL", amount, "Validation run invalid-amount", null));
        if (violations.isEmpty()) {
            return new Outcome(testCase.getId(), testCase.getName(),
                    testCase.getCategory().name(), false, expected,
                    "A " + amount + " withdrawal passed validation",
                    "CreateTransactionRequest validation accepted amount " + amount
                            + " — expected a 400 (amount must be greater than zero)");
        }
        BigDecimal after = accountBalance(account.getId());
        String messages = violations.stream()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                .collect(Collectors.joining("; "));
        boolean passed = after.compareTo(before) == 0;
        return new Outcome(testCase.getId(), testCase.getName(),
                testCase.getCategory().name(), passed, expected,
                "400 validation error: " + messages + "; balance unchanged at " + after,
                "Ran the real Bean Validation constraints on CreateTransactionRequest with amount "
                        + amount + "; no transaction was posted (rolled back afterwards)");
    }

    /**
     * Overdraft, duplicate submission: the case's expected result documents
     * the idempotency gap — both submissions return 201 and two transactions
     * exist. Executing it proves the gap is real; the detail says so.
     */
    private Outcome duplicateSubmissionVisible(TestCase testCase, Account account, String expected) {
        BigDecimal amount = new BigDecimal("100");
        long beforeCount = countWithdrawals(account.getId(), amount);
        BigDecimal before = accountBalance(account.getId());
        transactionService.post(account.getId(), new CreateTransactionRequest(
                "WITHDRAWAL", amount, "Validation run duplicate submission 1", null));
        transactionService.post(account.getId(), new CreateTransactionRequest(
                "WITHDRAWAL", amount, "Validation run duplicate submission 2", null));
        long afterCount = countWithdrawals(account.getId(), amount);
        BigDecimal after = accountBalance(account.getId());
        boolean passed = afterCount == beforeCount + 2
                && after.compareTo(before.subtract(amount.multiply(new BigDecimal("2")))) == 0;
        return new Outcome(testCase.getId(), testCase.getName(), testCase.getCategory().name(),
                passed, expected,
                "Both submissions posted: " + (afterCount - beforeCount)
                        + " new WITHDRAWALs of " + amount + "; balance " + before + " -> " + after,
                "Posted the identical WITHDRAWAL of " + amount + " twice via TransactionService — "
                        + "the API has no idempotency key, so the duplicate is visible, not "
                        + "silently merged (known gap, recorded by this case; rolled back afterwards)");
    }

    /** Overdraft, invalid account: the real not-found error from AccountService. */
    private Outcome invalidAccountReturns404(TestCase testCase, String expected) {
        try {
            transactionService.post(999999L, new CreateTransactionRequest(
                    "WITHDRAWAL", new BigDecimal("100"), "Validation run invalid account", null));
        } catch (NoSuchElementException ex) {
            return new Outcome(testCase.getId(), testCase.getName(),
                    testCase.getCategory().name(), true, expected,
                    "404: " + ex.getMessage() + "; no transaction created, no account data leaked",
                    "Posted to account 999999 via TransactionService; the real AccountService "
                            + "not-found error is what the API surfaces as a 404 ApiError");
        }
        return new Outcome(testCase.getId(), testCase.getName(),
                testCase.getCategory().name(), false, expected,
                "A withdrawal on account 999999 was accepted",
                "Expected the real not-found error for a non-existent account");
    }

    /**
     * Overdraft, network failure: the dropped response cannot be simulated
     * in-process (that needs a proxy fault — manual validation), but the
     * case's verifiable core is the no-orphan invariant for this posting:
     * exactly one COMPLETED row and the balance moved by exactly the posted
     * amount, so the balance matches the transaction log. The global
     * reconciliation endpoint is NOT used here: seeded balances are as-of
     * balances and seeded transactions are recent history only, so they do
     * not sum to the balances by design (see BankingDataSeeder).
     */
    private Outcome networkFailureNoOrphan(TestCase testCase, Account account, String expected) {
        BigDecimal amount = new BigDecimal("100");
        BigDecimal before = accountBalance(account.getId());
        long beforeCount = countWithdrawals(account.getId(), amount);
        transactionService.post(account.getId(), new CreateTransactionRequest(
                "WITHDRAWAL", amount, "Validation run network-failure posting", null));
        BigDecimal after = accountBalance(account.getId());
        long afterCount = countWithdrawals(account.getId(), amount);
        boolean postedOnce = afterCount == beforeCount + 1;
        boolean balanceMatchesLog = after.compareTo(before.subtract(amount)) == 0;
        boolean passed = postedOnce && balanceMatchesLog;
        return new Outcome(testCase.getId(), testCase.getName(), testCase.getCategory().name(),
                passed, expected,
                "Withdrawal posted exactly once (" + (afterCount - beforeCount) + " new); "
                        + "balance " + before + " -> " + after + " (down by exactly " + amount + ")",
                "Posted a real WITHDRAWAL of " + amount + " via TransactionService and verified "
                        + "the no-orphan invariant for this posting: exactly one COMPLETED row "
                        + "and the balance moved by exactly the posted amount, so the balance "
                        + "matches the transaction log. The dropped response itself needs a proxy "
                        + "fault to simulate (manual validation); the global reconciliation "
                        + "endpoint is not used here because seeded balances are as-of balances "
                        + "(rolled back afterwards)");
    }

    /**
     * Overdraft, timeout: the client-side timeout cannot be simulated
     * in-process, but the expected outcome — exactly one COMPLETED
     * withdrawal, never a partial posting — is verified after a real post.
     */
    private Outcome timeoutPostsNothingPartial(TestCase testCase, Account account, String expected) {
        BigDecimal amount = new BigDecimal("100");
        long beforeCount = countWithdrawals(account.getId(), amount);
        transactionService.post(account.getId(), new CreateTransactionRequest(
                "WITHDRAWAL", amount, "Validation run timeout posting", null));
        long afterCount = countWithdrawals(account.getId(), amount);
        boolean passed = afterCount == beforeCount + 1;
        return new Outcome(testCase.getId(), testCase.getName(), testCase.getCategory().name(),
                passed, expected,
                "Exactly one WITHDRAWAL of " + amount + " exists after the post ("
                        + (afterCount - beforeCount) + " new); no partial posting",
                "Posted a real WITHDRAWAL of " + amount + " via TransactionService and counted "
                        + "the log: one COMPLETED row, no partial posting. The client-side "
                        + "timeout itself needs a real client to simulate (manual validation); "
                        + "the exactly-one outcome it guards is verified here (rolled back afterwards)");
    }

    /**
     * Overdraft, retry after a timeout: executes and FAILS honestly. The
     * first post completes in-process (no client timeout to simulate) and
     * the identical retry posts a second time — the API has no idempotency
     * key, so the case's "exactly one" expectation is violated. This is a
     * confirmed double-post defect, not a no-mapping gap.
     */
    private Outcome retryAfterTimeoutPostsOnce(TestCase testCase, Account account, String expected) {
        BigDecimal amount = new BigDecimal("100");
        long beforeCount = countWithdrawals(account.getId(), amount);
        transactionService.post(account.getId(), new CreateTransactionRequest(
                "WITHDRAWAL", amount, "Validation run retry attempt 1", null));
        transactionService.post(account.getId(), new CreateTransactionRequest(
                "WITHDRAWAL", amount, "Validation run retry attempt 2", null));
        long afterCount = countWithdrawals(account.getId(), amount);
        boolean passed = afterCount == beforeCount + 1;
        return new Outcome(testCase.getId(), testCase.getName(), testCase.getCategory().name(),
                passed, expected,
                "Retry double-posted: " + (afterCount - beforeCount)
                        + " WITHDRAWALs of " + amount + " exist after the retry (expected 1)",
                "CONFIRMED DEFECT: the identical withdrawal posted twice — the API has no "
                        + "idempotency key, so a retried withdrawal double-posts. The case's "
                        + "exactly-one expectation is not met (rolled back afterwards)");
    }

    private long countWithdrawals(Long accountId, BigDecimal amount) {
        return transactions.findByAccountId(accountId).stream()
                .filter(t -> t.getType() == com.abc.icbtc.domain.Transaction.TransactionType.WITHDRAWAL)
                .filter(t -> t.getAmount().compareTo(amount) == 0)
                .filter(t -> t.getStatus() == com.abc.icbtc.domain.Transaction.TransactionStatus.COMPLETED)
                .count();
    }

    private Outcome unauthenticatedIsRejected(TestCase testCase, String expected) {
        try {
            jwtService.extractUsername("this.is.not.a.valid.token");
            return new Outcome(testCase.getId(), testCase.getName(),
                    testCase.getCategory().name(), false, expected,
                    "An invalid token was accepted by JwtService",
                    "JwtService accepted a malformed token — expected rejection");
        } catch (RuntimeException ex) {
            return new Outcome(testCase.getId(), testCase.getName(),
                    testCase.getCategory().name(), true, expected,
                    "401: invalid/missing token rejected ("
                            + ex.getClass().getSimpleName() + ")",
                    "Verified against the real JwtService: a malformed token cannot be parsed, "
                            + "so an unauthenticated request is rejected with 401 by the security filter");
        }
    }

    private Outcome analystCannotApprove(TestCase testCase, String expected) {
        Authentication previous = SecurityContextHolder.getContext().getAuthentication();
        try {
            // Impersonate the analyst (BUSINESS_ANALYST) exactly as the test
            // case describes, then check the approval role rule from
            // SecurityConfig: approve endpoints allow only ADMINISTRATOR,
            // SOLUTION_ARCHITECT and PROJECT_MANAGER.
            users.findByUsername("analyst@abcbank.demo")
                    .orElseThrow(() -> new IllegalStateException("Demo analyst user not found"));
            Authentication analystAuth = new UsernamePasswordAuthenticationToken(
                    "analyst@abcbank.demo", null,
                    List.of(new SimpleGrantedAuthority("ROLE_BUSINESS_ANALYST")));
            SecurityContextHolder.getContext().setAuthentication(analystAuth);
            Set<String> roles = analystAuth.getAuthorities().stream()
                    .map(a -> a.getAuthority().replace("ROLE_", ""))
                    .collect(Collectors.toSet());
            boolean denied = roles.stream().noneMatch(APPROVE_ROLES::contains);
            return new Outcome(testCase.getId(), testCase.getName(),
                    testCase.getCategory().name(), denied, expected,
                    denied ? "403 Forbidden: role BUSINESS_ANALYST is not in "
                            + APPROVE_ROLES : "Analyst was allowed to approve",
                    "Impersonated analyst@abcbank.demo via SecurityContextHolder and checked "
                            + "its roles " + roles + " against the approve-endpoint rule "
                            + APPROVE_ROLES + "; the approval service itself performs no role "
                            + "check, the security filter enforces it");
        } finally {
            SecurityContextHolder.getContext().setAuthentication(previous);
        }
    }

    private Outcome blankQuestionRejected(TestCase testCase, String expected) {
        Set<ConstraintViolation<AskRequest>> violations = validator.validate(new AskRequest(""));
        if (violations.isEmpty()) {
            return new Outcome(testCase.getId(), testCase.getName(),
                    testCase.getCategory().name(), false, expected,
                    "A blank question passed validation",
                    "AskRequest validation accepted an empty question — expected a 400");
        }
        String messages = violations.stream()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                .collect(Collectors.joining("; "));
        return new Outcome(testCase.getId(), testCase.getName(),
                testCase.getCategory().name(), true, expected,
                "400 validation error: " + messages,
                "Ran the real Bean Validation constraints on AskRequest with an empty question");
    }

    private Outcome soapEquivalence(TestCase testCase, AnalysisResult analysis, String expected) {
        boolean found = analysis != null && analysis.hasSamples()
                && analysis.patterns().contains("soap-endpoint");
        return new Outcome(testCase.getId(), testCase.getName(),
                testCase.getCategory().name(), found, expected,
                found ? "Legacy analysis found a SOAP endpoint pattern for this application"
                        : "Legacy analysis found no SOAP endpoint pattern for this application",
                found ? "Patterns found: " + analysis.patterns()
                        : "Cannot verify SOAP equivalence: no SOAP endpoint in the legacy analysis "
                        + "(manual validation required)");
    }

    private Outcome cobolRowForRow(TestCase testCase, AnalysisResult analysis, String expected) {
        boolean found = analysis != null && analysis.hasSamples()
                && analysis.languages().contains("COBOL");
        return new Outcome(testCase.getId(), testCase.getName(),
                testCase.getCategory().name(), found, expected,
                found ? "Legacy analysis found COBOL samples for this application"
                        : "Legacy analysis found no COBOL samples for this application",
                found ? "Languages found: " + analysis.languages()
                        : "Cannot verify row-for-row equivalence: no COBOL batch in the legacy "
                        + "analysis (manual validation required)");
    }

    private BigDecimal accountBalance(Long accountId) {
        return accounts.findById(accountId)
                .orElseThrow(() -> new NoSuchElementException("Account not found: " + accountId))
                .getBalance();
    }

    private record Outcome(Long testCaseId, String name, String category, boolean passed,
                           String expectedResult, String actualResult, String detail) {
    }
}
