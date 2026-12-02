package com.abc.icbtc.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.abc.icbtc.domain.Account;
import com.abc.icbtc.repository.AccountRepository;
import com.abc.icbtc.repository.TransactionRepository;
import com.abc.icbtc.web.dto.CreateTransactionRequest;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * account numbers in exception messages are masked —
 * a frozen account's number never appears in full in the 400 message.
 */
class TransactionServiceMaskingTest {

    @Test
    void inactiveAccountErrorMasksTheAccountNumber() {
        Account frozen = mock(Account.class);
        when(frozen.getStatus()).thenReturn(Account.AccountStatus.FROZEN);
        when(frozen.getAccountNumber()).thenReturn("SAV-100001");
        AccountService accountService = mock(AccountService.class);
        when(accountService.findById(7L)).thenReturn(frozen);
        TransactionService service = new TransactionService(
                mock(TransactionRepository.class), mock(AccountRepository.class), accountService);

        assertThatThrownBy(() -> service.post(7L,
                new CreateTransactionRequest("DEPOSIT", new BigDecimal("10.00"),
                        "test deposit", null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("***0001")
                .hasMessageNotContaining("SAV-100001");
    }

    @Test
    void fullAccountNumberStillReturnedForLegitimateViews() {
        // The masking applies to logs/audit/exception messages only: the
        // banking API responses still carry the full number. That is
        // covered by BankingDomainIntegrationTest; here we assert the
        // mapper itself does not mask.
        Account account = mock(Account.class);
        when(account.getAccountNumber()).thenReturn("SAV-100001");

        assertThat(TransactionService.toResponse(
                new com.abc.icbtc.domain.Transaction("TXN-TEST1", account,
                        com.abc.icbtc.domain.Transaction.TransactionType.DEPOSIT,
                        new BigDecimal("10.00"), "USD", "test", null)).accountNumber())
                .isEqualTo("SAV-100001");
    }
}
