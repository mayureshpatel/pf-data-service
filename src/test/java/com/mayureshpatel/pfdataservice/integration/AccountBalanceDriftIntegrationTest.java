package com.mayureshpatel.pfdataservice.integration;

import com.mayureshpatel.pfdataservice.BaseIntegrationTest;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionCreateRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionUpdateRequest;
import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionDto;
import com.mayureshpatel.pfdataservice.exception.DuplicateImportException;
import com.mayureshpatel.pfdataservice.service.TransactionImportService;
import com.mayureshpatel.pfdataservice.service.TransactionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("Account balance vs transactions (PF-873)")
class AccountBalanceDriftIntegrationTest extends BaseIntegrationTest {

    private static final Long USER = 1L;
    private static final long CHECKING = 1L;
    private static final long SAVINGS = 2L;
    private static final String INCOME = "INCOME";
    private static final OffsetDateTime WHEN = OffsetDateTime.of(2031, 5, 5, 12, 0, 0, 0, ZoneOffset.UTC);

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private TransactionImportService importService;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private DataSource dataSource;

    private BigDecimal checkingGap;
    private BigDecimal savingsGap;

    @BeforeEach
    void seed() {
        ResourceDatabasePopulator populator = new ResourceDatabasePopulator();
        populator.addScript(new ClassPathResource("test-data-baseline.sql"));
        populator.execute(dataSource);
        checkingGap = gap(CHECKING);
        savingsGap = gap(SAVINGS);
    }

    private BigDecimal gap(long accountId) {
        BigDecimal stored = jdbcClient.sql("select current_balance from accounts where id = :id").param("id", accountId).query(BigDecimal.class).single();
        BigDecimal signed = jdbcClient.sql("""
                        select coalesce(sum(case
                                when type in ('INCOME', 'TRANSFER_IN', 'CONTRIBUTION', 'EMPLOYER_CONTRIBUTION', 'EARNINGS', 'REFUND') then abs(amount)
                                when type = 'ADJUSTMENT' then amount
                                else -abs(amount) end), 0)
                        from transactions where account_id = :id and deleted_at is null
                        """)
                .param("id", accountId).query(BigDecimal.class).single();
        return stored.subtract(signed);
    }

    private void assertNoDrift(String after) {
        assertEquals(0, checkingGap.compareTo(gap(CHECKING)), "checking drifted after " + after + ": " + gap(CHECKING) + " vs " + checkingGap);
        assertEquals(0, savingsGap.compareTo(gap(SAVINGS)), "savings drifted after " + after + ": " + gap(SAVINGS) + " vs " + savingsGap);
    }

    private int create(long accountId, String type, String amount) {
        return transactionService.createTransaction(USER, TransactionCreateRequest.builder()
                .accountId(accountId).amount(new BigDecimal(amount)).transactionDate(WHEN).description("drift " + type).type(type).build());
    }

    private TransactionUpdateRequest edit(long id, long accountId, String type, String amount) {
        return TransactionUpdateRequest.builder()
                .id(id).accountId(accountId).amount(new BigDecimal(amount)).transactionDate(WHEN).description("drift edited").type(type).build();
    }

    @Test
    @DisplayName("should keep the balance in step through create, edit, move, transfer marking and delete")
    void shouldKeepTheBalanceInStepThroughEveryWrite() {
        long income = create(CHECKING, INCOME, "100.00");
        long expense = create(CHECKING, "EXPENSE", "40.00");
        long other = create(SAVINGS, "EXPENSE", "15.00");
        assertNoDrift("create");

        transactionService.updateTransaction(USER, edit(income, CHECKING, INCOME, "250.00"));
        assertNoDrift("editing an amount");

        transactionService.updateTransaction(USER, edit(expense, CHECKING, INCOME, "40.00"));
        assertNoDrift("editing a type");

        long refund = create(CHECKING, "REFUND", "22.50");
        transactionService.updateTransaction(USER, edit(refund, CHECKING, "EXPENSE", "22.50"));
        assertNoDrift("a refund and retyping it");

        transactionService.updateTransaction(USER, edit(expense, SAVINGS, INCOME, "60.00"));
        assertNoDrift("moving to another account");

        transactionService.markAsTransfer(USER, List.of(income, expense));
        assertNoDrift("marking as transfers");

        transactionService.unmarkAsTransfer(USER, List.of(income, expense));
        assertNoDrift("unmarking transfers");

        transactionService.deleteTransaction(USER, other);
        assertNoDrift("deleting one");

        transactionService.deleteTransactions(USER, List.of(income, expense, refund));
        assertNoDrift("bulk delete");
    }

    @Test
    @DisplayName("should keep the balance in step through an import, a repeated import and a delete of its rows")
    void shouldKeepTheBalanceInStepThroughAnImport() {
        List<TransactionDto> batch = List.of(
                TransactionDto.builder().amount(new BigDecimal("12.34")).date(WHEN).description("import one").type(TransactionType.EXPENSE).build(),
                TransactionDto.builder().amount(new BigDecimal("500.00")).date(WHEN.plusDays(1)).description("import two").type(TransactionType.INCOME).build(),
                TransactionDto.builder().amount(new BigDecimal("75.00")).date(WHEN.plusDays(2)).description("import three").type(TransactionType.TRANSFER_IN).build());

        importService.saveTransactions(USER, CHECKING, batch, "drift.csv", "drift-hash", false);
        assertNoDrift("an import");

        assertThrows(DuplicateImportException.class,
                () -> importService.saveTransactions(USER, CHECKING, batch, "drift-again.csv", "drift-hash-2", false));
        assertNoDrift("the same rows imported again");

        List<Long> ids = jdbcClient.sql("select id from transactions where account_id = :id and description like 'import %'")
                .param("id", CHECKING).query(Long.class).list();
        transactionService.deleteTransactions(USER, ids);
        assertNoDrift("deleting the imported rows");
    }
}
