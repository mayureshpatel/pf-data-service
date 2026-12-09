package com.mayureshpatel.pfdataservice.repository.transaction;

import java.util.NavigableMap;
import com.mayureshpatel.pfdataservice.dto.report.explore.DateWindow;
import com.mayureshpatel.pfdataservice.repository.BaseRepositoryTest;
import com.mayureshpatel.pfdataservice.repository.transaction.NetWorthRepository.IncomeExpense;
import com.mayureshpatel.pfdataservice.repository.transaction.NetWorthRepository.StoryFlows;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@Import(NetWorthRepository.class)
@DisplayName("NetWorthRepository Integration Tests (PostgreSQL)")
class NetWorthRepositoryTest extends BaseRepositoryTest {

    private static final Long USER_1 = 1L;
    private static final long CHECKING = 1L;
    private static final long SAVINGS = 2L;
    private static final long OTHER_USERS_ACCOUNT = 4L;
    private static final String EXPENSE = "EXPENSE";
    private static final String INCOME = "INCOME";
    private static final String TRANSFER_IN = "TRANSFER_IN";
    private static final String TRANSFER_OUT = "TRANSFER_OUT";
    private static final String ADJUSTMENT = "ADJUSTMENT";
    private static final String AMOUNT_100 = "100.00";
    private static final String AMOUNT_30 = "30.00";
    private static final String AMOUNT_20 = "20.00";
    private static final DateWindow YEAR_2031 = new DateWindow(utc(2031, 1, 1), utc(2032, 1, 1));

    @Autowired
    private NetWorthRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    private static OffsetDateTime utc(int year, int month, int day) {
        return LocalDate.of(year, month, day).atStartOfDay().atOffset(ZoneOffset.UTC);
    }

    private long insert(long accountId, String type, String amount, OffsetDateTime date) {
        return jdbcClient.sql("""
                        insert into transactions (account_id, amount, date, description, type)
                        values (:accountId, :amount, :date, 'net worth test', :type)
                        returning id
                        """)
                .param("accountId", accountId)
                .param("amount", new BigDecimal(amount))
                .param("date", date)
                .param("type", type)
                .query(Long.class)
                .single();
    }

    @Test
    @DisplayName("FIND_MONTHLY_NET_FLOW counts contribution, employer contribution and earnings as inflow, and leaves MANUAL accounts out")
    void monthlyNetFlow_shouldCountNewTypesAsInflowAndSkipManualAccounts() {
        jdbcClient.sql("update accounts set balance_mode = 'MANUAL' where id = :id").param("id", SAVINGS).update();
        OffsetDateTime day = utc(2031, 3, 10);
        insert(CHECKING, "CONTRIBUTION", "10.00", day);
        insert(CHECKING, "EMPLOYER_CONTRIBUTION", "20.00", day);
        insert(CHECKING, "EARNINGS", "30.00", day);
        insert(SAVINGS, "CONTRIBUTION", "500.00", day);

        Map<Long, Map<YearMonth, BigDecimal>> flows = repository.findMonthlyNetFlow(USER_1, LocalDate.of(2031, 1, 1));

        assertMoney("130.00", flows.get(CHECKING).get(YearMonth.of(2031, 3)));
        assertFalse(flows.containsKey(SAVINGS));
    }

    @Test
    @DisplayName("a refund is an inflow in the monthly flows and is stored by the database (PF-1039)")
    void monthlyNetFlow_shouldCountARefundAsInflow() {
        insert(CHECKING, "REFUND", "50.00", utc(2031, 3, 10));

        Map<Long, Map<YearMonth, BigDecimal>> flows = repository.findMonthlyNetFlow(USER_1, LocalDate.of(2031, 1, 1));

        assertMoney("120.00", flows.get(CHECKING).get(YearMonth.of(2031, 3)));
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    @BeforeEach
    void seed() {
        insert(CHECKING, INCOME, AMOUNT_100, utc(2031, 3, 5));
        insert(CHECKING, EXPENSE, AMOUNT_30, utc(2031, 3, 20));
        insert(CHECKING, TRANSFER_OUT, AMOUNT_20, utc(2031, 4, 2));
        insert(CHECKING, ADJUSTMENT, "5.00", utc(2031, 4, 3));
        insert(SAVINGS, TRANSFER_IN, AMOUNT_20, utc(2031, 4, 2));
        long deleted = insert(CHECKING, EXPENSE, "999.00", utc(2031, 3, 12));
        jdbcClient.sql("update transactions set deleted_at = now() where id = :id").param("id", deleted).update();
        insert(OTHER_USERS_ACCOUNT, EXPENSE, "777.00", utc(2031, 3, 13));
    }

    @Test
    @DisplayName("should net each account's flows per month with the balance sign rules")
    void shouldNetEachAccountsFlowsPerMonthWithTheBalanceSignRules() {
        Map<Long, Map<YearMonth, BigDecimal>> flows = repository.findMonthlyNetFlow(USER_1, LocalDate.of(2031, 1, 1));

        assertMoney("70.00", flows.get(CHECKING).get(YearMonth.of(2031, 3)));
        assertMoney("-15.00", flows.get(CHECKING).get(YearMonth.of(2031, 4)));
        assertMoney("20.00", flows.get(SAVINGS).get(YearMonth.of(2031, 4)));
    }

    @Test
    @DisplayName("should include a transaction made on the last day of a month in that month")
    void shouldIncludeATransactionMadeOnTheLastDayOfAMonthInThatMonth() {
        insert(SAVINGS, EXPENSE, "10.00", OffsetDateTime.of(2031, 3, 31, 23, 30, 0, 0, ZoneOffset.UTC));

        Map<Long, Map<YearMonth, BigDecimal>> flows = repository.findMonthlyNetFlow(USER_1, LocalDate.of(2031, 1, 1));

        assertMoney("-10.00", flows.get(SAVINGS).get(YearMonth.of(2031, 3)));
    }

    @Test
    @DisplayName("should only look from the given month onward")
    void shouldOnlyLookFromTheGivenMonthOnward() {
        Map<Long, Map<YearMonth, BigDecimal>> flows = repository.findMonthlyNetFlow(USER_1, LocalDate.of(2031, 4, 1));

        assertFalse(flows.get(CHECKING).containsKey(YearMonth.of(2031, 3)));
        assertMoney("-15.00", flows.get(CHECKING).get(YearMonth.of(2031, 4)));
    }

    @Test
    @DisplayName("should split deposits, withdrawals and other per account")
    void shouldSplitDepositsWithdrawalsAndOtherPerAccount() {
        Map<Long, StoryFlows> story = repository.findStoryFlows(USER_1, YEAR_2031);

        StoryFlows checking = story.get(CHECKING);
        assertMoney(AMOUNT_100, checking.deposits());
        assertMoney("50.00", checking.withdrawals());
        assertMoney("5.00", checking.interestAndAdjustments());
        assertMoney(AMOUNT_20, story.get(SAVINGS).deposits());
    }

    @Test
    @DisplayName("should count a plain transfer as money out and keep an adjustment signed")
    void shouldCountAPlainTransferAsMoneyOutAndKeepAnAdjustmentSigned() {
        insert(SAVINGS, "TRANSFER", "7.00", utc(2031, 5, 1));
        insert(SAVINGS, ADJUSTMENT, "-3.00", utc(2031, 5, 2));

        StoryFlows savings = repository.findStoryFlows(USER_1, YEAR_2031).get(SAVINGS);

        assertMoney("7.00", savings.withdrawals());
        assertMoney("-3.00", savings.interestAndAdjustments());
        assertMoney(AMOUNT_20, savings.deposits());
    }

    @Test
    @DisplayName("should sign a plain transfer as money out in the monthly flows")
    void shouldSignAPlainTransferAsMoneyOutInTheMonthlyFlows() {
        insert(SAVINGS, "TRANSFER", "7.00", utc(2031, 5, 1));

        Map<Long, Map<YearMonth, BigDecimal>> flows = repository.findMonthlyNetFlow(USER_1, LocalDate.of(2031, 1, 1));

        assertMoney("-7.00", flows.get(SAVINGS).get(YearMonth.of(2031, 5)));
    }

    @Test
    @DisplayName("should total income and expense but not transfers or adjustments")
    void shouldTotalIncomeAndExpenseButNotTransfersOrAdjustments() {
        IncomeExpense totals = repository.findIncomeExpense(USER_1, List.of(), YEAR_2031);

        assertMoney(AMOUNT_100, totals.income());
        assertMoney(AMOUNT_30, totals.expense());
        assertMoney(AMOUNT_30, repository.findExpense(USER_1, List.of(), YEAR_2031));
    }

    @Test
    @DisplayName("should limit income and expense to the given accounts")
    void shouldLimitIncomeAndExpenseToTheGivenAccounts() {
        insert(SAVINGS, EXPENSE, "8.00", utc(2031, 6, 1));

        IncomeExpense savings = repository.findIncomeExpense(USER_1, List.of(SAVINGS), YEAR_2031);

        assertMoney("0", savings.income());
        assertMoney("8.00", savings.expense());
    }

    @Test
    @DisplayName("should never count soft-deleted rows or another user's accounts")
    void shouldNeverCountSoftDeletedRowsOrAnotherUsersAccounts() {
        IncomeExpense totals = repository.findIncomeExpense(USER_1, List.of(), YEAR_2031);
        Map<Long, Map<YearMonth, BigDecimal>> flows = repository.findMonthlyNetFlow(USER_1, LocalDate.of(2031, 1, 1));

        assertMoney(AMOUNT_30, totals.expense());
        assertFalse(flows.containsKey(OTHER_USERS_ACCOUNT));
    }

    @Test
    @DisplayName("should respect the half-open window at both ends")
    void shouldRespectTheHalfOpenWindowAtBothEnds() {
        DateWindow june = new DateWindow(utc(2031, 6, 1), utc(2031, 7, 1));
        insert(SAVINGS, EXPENSE, "1.00", utc(2031, 6, 1));
        insert(SAVINGS, EXPENSE, "2.00", utc(2031, 6, 30));
        insert(SAVINGS, EXPENSE, "4.00", utc(2031, 7, 1));
        insert(SAVINGS, EXPENSE, "8.00", utc(2031, 5, 31));

        IncomeExpense totals = repository.findIncomeExpense(USER_1, List.of(SAVINGS), june);

        assertMoney("3.00", totals.expense());
    }

    @Test
    @DisplayName("should give each of the user's accounts the date of its first live transaction")
    void firstTransactionDates() {
        jdbcClient.sql("update transactions set deleted_at = current_timestamp").update();
        insert(CHECKING, EXPENSE, AMOUNT_20, utc(2019, 5, 3));
        insert(CHECKING, EXPENSE, AMOUNT_20, utc(2021, 1, 1));
        insert(OTHER_USERS_ACCOUNT, EXPENSE, AMOUNT_20, utc(2018, 1, 1));

        Map<Long, LocalDate> dates = repository.findFirstTransactionDates(USER_1);

        assertEquals(LocalDate.of(2019, 5, 3), dates.get(CHECKING));
        assertFalse(dates.containsKey(SAVINGS));
        assertFalse(dates.containsKey(OTHER_USERS_ACCOUNT));
    }

    @Test
    @DisplayName("should give each of the user's accounts its recorded balances by date")
    void recordedBalances() {
        jdbcClient.sql("delete from account_snapshots").update();
        for (long account : new long[]{SAVINGS, OTHER_USERS_ACCOUNT}) {
            jdbcClient.sql("insert into account_snapshots (account_id, snapshot_date, balance) values (:id, :date, 12.50)")
                    .param("id", account).param("date", LocalDate.of(2020, 2, 2)).update();
        }

        Map<Long, NavigableMap<LocalDate, BigDecimal>> recorded = repository.findRecordedBalances(USER_1);

        assertMoney("12.50", recorded.get(SAVINGS).get(LocalDate.of(2020, 2, 2)));
        assertFalse(recorded.containsKey(OTHER_USERS_ACCOUNT));
    }
}
