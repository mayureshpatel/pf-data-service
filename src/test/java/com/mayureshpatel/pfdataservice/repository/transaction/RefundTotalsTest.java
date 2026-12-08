package com.mayureshpatel.pfdataservice.repository.transaction;

import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;
import com.mayureshpatel.pfdataservice.dto.budget.BudgetCreateRequest;
import com.mayureshpatel.pfdataservice.dto.report.explore.DateWindow;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreFilter;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreGroupBy;
import com.mayureshpatel.pfdataservice.repository.BaseRepositoryTest;
import com.mayureshpatel.pfdataservice.repository.budget.BudgetRepository;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.specification.TransactionSpecification;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Import({TransactionReportRepository.class, NetWorthRepository.class, ExploreRepository.class, BudgetRepository.class, MerchantRepository.class, TransactionRepository.class})
@DisplayName("Refunds are netted out of spending totals (PF-1039)")
class RefundTotalsTest extends BaseRepositoryTest {

    private static final String EXPENSE = "EXPENSE";
    private static final String REFUND = "REFUND";
    private static final String REFUNDED = "50.00";
    private static final long USER = 1L;
    private static final long CATEGORY = 6L;
    private static final long MERCHANT = 1L;
    private static final OffsetDateTime START = OffsetDateTime.parse("2037-04-01T00:00:00Z");
    private static final OffsetDateTime END = OffsetDateTime.parse("2037-05-01T00:00:00Z");

    @Autowired
    private JdbcClient jdbcClient;
    @Autowired
    private TransactionReportRepository reports;
    @Autowired
    private NetWorthRepository netWorth;
    @Autowired
    private ExploreRepository explore;
    @Autowired
    private BudgetRepository budgets;
    @Autowired
    private MerchantRepository merchants;
    @Autowired
    private TransactionRepository transactions;

    private void insert(String type, String amount, Long categoryId) {
        jdbcClient.sql("""
                        insert into transactions (account_id, category_id, merchant_id, amount, date, description, type)
                        values (1, :category, :merchant, :amount, '2037-04-10T00:00:00Z', 'refund total test', :type)
                        """)
                .param("category", categoryId)
                .param("merchant", MERCHANT)
                .param("amount", new BigDecimal(amount))
                .param("type", type)
                .update();
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    private void assertSpending(String expected) {
        assertMoney(expected, reports.getSumByDateRange(USER, START, END, TransactionType.EXPENSE));
        assertMoney("0", reports.getSumByDateRange(USER, START, END, TransactionType.INCOME));
        assertMoney(expected, reports.findCategoryTotals(USER, START, END).get(0).total());
        assertMoney(expected, merchants.findMerchantTotals(USER, START, END).get(0).total());
        List<Object[]> monthly = reports.findMonthlySums(USER, LocalDate.of(2037, 4, 1));
        assertEquals(1, monthly.size());
        assertEquals(EXPENSE, monthly.get(0)[2]);
        assertMoney(expected, (BigDecimal) monthly.get(0)[3]);
        var totals = netWorth.findIncomeExpense(USER, List.of(), new DateWindow(START, END));
        assertMoney(expected, totals.expense());
        assertMoney("0", totals.income());
        budgets.insert(BudgetCreateRequest.builder()
                .userId(USER).categoryId(CATEGORY).amount(new BigDecimal("1000.00")).month(4).year(2037).build());
        assertMoney(expected, budgets.findBudgetStatusByUserIdAndMonthAndYear(USER, 4, 2037).stream()
                .filter(status -> status.category().id().equals(CATEGORY))
                .findFirst().orElseThrow().spentAmount());
    }

    @Test
    @DisplayName("a refund is never offered as one side of a transfer")
    void shouldKeepRefundsOutOfTransferMatching() {
        insert(REFUND, REFUNDED, CATEGORY);

        assertEquals(0, transactions.findRecentNonTransferTransactions(USER, LocalDate.of(2037, 4, 1)).size());
    }

    @Test
    @DisplayName("filtering the list by expense shows the refunds inside the spending figure")
    void shouldListRefundsUnderTheExpenseFilter() {
        insert(EXPENSE, "200.00", CATEGORY);
        insert(REFUND, REFUNDED, CATEGORY);
        insert("INCOME", "10.00", CATEGORY);
        var filter = new TransactionSpecification.TransactionFilter(null, TransactionType.EXPENSE, "refund total test",
                null, null, null, null, null, null, null);

        var page = transactions.findAll(TransactionSpecification.buildWhereClause(USER, filter), PageRequest.of(0, 10));

        assertEquals(2, page.getTotalElements());
    }

    @Test
    @DisplayName("a refund lowers spending and adds no income")
    void shouldNetARefundAgainstAnExpense() {
        insert(EXPENSE, "200.00", CATEGORY);
        insert(REFUND, REFUNDED, CATEGORY);

        assertSpending("150.00");
    }

    @Test
    @DisplayName("a month with only a refund has negative spending")
    void shouldShowNegativeSpendingForARefundOnlyMonth() {
        insert(REFUND, REFUNDED, CATEGORY);

        assertSpending("-50.00");
    }

    @Test
    @DisplayName("the report groups carry net spending and the refunded amount")
    void shouldGroupRefundsInReports() {
        insert(EXPENSE, "200.00", CATEGORY);
        insert(EXPENSE, "100.00", CATEGORY);
        insert(REFUND, REFUNDED, CATEGORY);
        DateWindow window = new DateWindow(START, END);

        var row = explore.findGroups(USER, ExploreGroupBy.ACCOUNT, ExploreFilter.none(), window).get(0);

        assertMoney("250.00", row.expense());
        assertMoney(REFUNDED, row.refunded());
        assertEquals(2, row.expenseCount());
        assertEquals(1, row.refundCount());
        assertMoney("0", row.income());
        assertEquals(0, explore.countExcluded(USER, ExploreFilter.none(), window));
    }

    @Test
    @DisplayName("an uncategorized refund lowers the uncategorized total and needs a category")
    void shouldNetAndCountAnUncategorizedRefund() {
        BigDecimal before = reports.getUncategorizedExpenseTotals(USER);
        long countBefore = reports.getUncategorizedExpenseCount(USER);

        insert(REFUND, REFUNDED, null);

        assertMoney(before.subtract(new BigDecimal(REFUNDED)).toPlainString(), reports.getUncategorizedExpenseTotals(USER));
        assertEquals(countBefore + 1, reports.getUncategorizedExpenseCount(USER));
    }
}
