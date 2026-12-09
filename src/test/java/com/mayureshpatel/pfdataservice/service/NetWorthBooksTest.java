package com.mayureshpatel.pfdataservice.service;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import java.util.TreeMap;
import java.time.YearMonth;
import com.mayureshpatel.pfdataservice.domain.account.BalanceMode;
import com.mayureshpatel.pfdataservice.domain.TableAudit;
import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.domain.account.AccountType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;

import com.mayureshpatel.pfdataservice.dto.report.networth.NetWorthGroupBy;
import com.mayureshpatel.pfdataservice.dto.report.networth.NetWorthGroupDto;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("NetWorthBooks Unit Tests")
class NetWorthBooksTest {
    private static final String CREDIT_CARD = "CREDIT_CARD";
    private static final String LOAN = "LOAN";
    private static final String FIVE_HUNDRED = "500.00";
    private static final String MINUS_FIVE_HUNDRED = "-500.00";

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 25);
    private static final OffsetDateTime LONG_AGO = OffsetDateTime.of(2020, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);

    private final NetWorthBooks books = new NetWorthBooks(Map.of(), Map.of(), Map.of(), TODAY);

    private static Account account(long id, String typeCode, boolean asset, String balance) {
        return Account.builder()
                .id(id).userId(1L).name(typeCode + id)
                .type(AccountType.builder().code(typeCode).label(typeCode).asset(asset).build())
                .currentBalance(new BigDecimal(balance))
                .audit(TableAudit.builder().createdAt(LONG_AGO).build())
                .build();
    }

    private NetWorthBooks.Position position(Account... accounts) {
        return books.position(List.of(accounts), TODAY);
    }

    @Test
    @DisplayName("should contribute -500 to net worth for a liability stored as +500")
    void position_liabilityStoredPositive() {
        NetWorthBooks.Position position = position(account(1, CREDIT_CARD, false, FIVE_HUNDRED));

        assertEquals(0, new BigDecimal(FIVE_HUNDRED).compareTo(position.debts()));
        assertEquals(0, new BigDecimal(MINUS_FIVE_HUNDRED).compareTo(position.netWorth()));
    }

    @Test
    @DisplayName("should contribute -500 to net worth for a liability stored as -500")
    void position_liabilityStoredNegative() {
        NetWorthBooks.Position position = position(account(1, CREDIT_CARD, false, MINUS_FIVE_HUNDRED));

        assertEquals(0, new BigDecimal(FIVE_HUNDRED).compareTo(position.debts()));
        assertEquals(0, new BigDecimal(MINUS_FIVE_HUNDRED).compareTo(position.netWorth()));
    }

    @Test
    @DisplayName("should count a LOAN account as debt and not as liquid cash")
    void position_loanIsDebtNotLiquid() {
        NetWorthBooks.Position position = position(account(1, LOAN, false, "-12000.00"));

        assertEquals(0, new BigDecimal("12000.00").compareTo(position.debts()));
        assertEquals(0, BigDecimal.ZERO.compareTo(position.assets()));
        assertEquals(0, BigDecimal.ZERO.compareTo(position.liquid()));
    }

    @Test
    @DisplayName("should sum a liability stored as +500 and one stored as -500 to the same -500")
    void sum_liabilityStoredEitherWay() {
        BigDecimal positive = books.sum(List.of(account(1, CREDIT_CARD, false, FIVE_HUNDRED)), TODAY);
        BigDecimal negative = books.sum(List.of(account(2, CREDIT_CARD, false, MINUS_FIVE_HUNDRED)), TODAY);

        assertEquals(0, new BigDecimal(MINUS_FIVE_HUNDRED).compareTo(positive));
        assertEquals(0, new BigDecimal(MINUS_FIVE_HUNDRED).compareTo(negative));
        assertEquals(0, new BigDecimal(MINUS_FIVE_HUNDRED).compareTo(books.sumOrNull(List.of(account(1, LOAN, false, FIVE_HUNDRED)), TODAY)));
    }

    @Test
    @DisplayName("should leave an asset sum signed as stored")
    void sum_assetUnchanged() {
        assertEquals(0, new BigDecimal("-20.00").compareTo(books.sum(List.of(account(1, "CHECKING", true, "-20.00")), TODAY)));
    }

    @Test
    @DisplayName("should give a +500 and a -500 liability the identical DEBT group balance and series")
    void group_liabilityStoredEitherWay() {
        LocalDate monthEnd = LocalDate.of(2026, 10, 31);
        NetWorthGroupBuilder.Context context = new NetWorthGroupBuilder.Context(List.of(TODAY, monthEnd), TODAY, TODAY, TODAY);

        NetWorthGroupDto positive = NetWorthGroupBuilder.build(NetWorthGroupBy.TYPE, List.of(account(1, CREDIT_CARD, false, FIVE_HUNDRED)), books, context, Map.of()).get(0);
        NetWorthGroupDto negative = NetWorthGroupBuilder.build(NetWorthGroupBy.TYPE, List.of(account(2, CREDIT_CARD, false, MINUS_FIVE_HUNDRED)), books, context, Map.of()).get(0);

        assertEquals(0, new BigDecimal(MINUS_FIVE_HUNDRED).compareTo(positive.balance()));
        assertEquals(0, positive.balance().compareTo(negative.balance()));
        assertEquals(0, positive.previousBalance().compareTo(negative.previousBalance()));
        assertEquals(0, positive.comparisonBalance().compareTo(negative.comparisonBalance()));
        assertEquals(positive.series().size(), negative.series().size());
        for (int i = 0; i < positive.series().size(); i++) {
            assertEquals(0, positive.series().get(i).compareTo(negative.series().get(i)));
        }
    }

    private static final LocalDate END_2023 = LocalDate.of(2023, 12, 31);

    private static Account added(long id, String typeCode, boolean asset, String balance, LocalDate openedOn, BalanceMode mode) {
        return account(id, typeCode, asset, balance).toBuilder()
                .openedOn(openedOn)
                .balanceMode(mode)
                .audit(TableAudit.builder().createdAt(TODAY.atStartOfDay().atOffset(ZoneOffset.UTC)).build())
                .build();
    }

    @Test
    @DisplayName("should show a repaid loan as owed in the months between its opening date and repayment")
    void balance_loanOwedSinceOpeningDate() {
        NetWorthBooks loanBooks = new NetWorthBooks(
                Map.of(1L, Map.of(YearMonth.of(2024, 4), new BigDecimal("17500.00"))),
                Map.of(1L, LocalDate.of(2024, 4, 24)), Map.of(), TODAY);
        Account loan = added(1, LOAN, false, "0.00", LocalDate.of(2015, 1, 1), BalanceMode.DERIVED);

        assertEquals(0, new BigDecimal("-17500.00").compareTo(loanBooks.balance(loan, END_2023)));
        assertEquals(0, BigDecimal.ZERO.compareTo(loanBooks.balance(loan, LocalDate.of(2024, 4, 30))));
        assertNull(loanBooks.balance(loan, LocalDate.of(2014, 12, 31)));
    }

    @Test
    @DisplayName("should count from the first transaction when it is earlier than the opening date or there is none")
    void balance_firstTransactionWinsWhenEarlier() {
        NetWorthBooks withHistory = new NetWorthBooks(Map.of(), Map.of(1L, LocalDate.of(2022, 3, 5)), Map.of(), TODAY);

        for (LocalDate openedOn : new LocalDate[]{null, LocalDate.of(2025, 1, 1)}) {
            Account checking = added(1, "CHECKING", true, "10.00", openedOn, BalanceMode.DERIVED);
            assertNotNull(withHistory.balance(checking, LocalDate.of(2022, 3, 31)));
            assertNull(withHistory.balance(checking, LocalDate.of(2022, 2, 28)));
        }
    }

    @Test
    @DisplayName("should count from the day it was added when there is no opening date and no transaction")
    void balance_createdDateWithoutHistory() {
        Account fresh = added(1, "SAVINGS", true, "10.00", null, BalanceMode.DERIVED);

        assertNull(books.balance(fresh, END_2023));
        assertNotNull(books.balance(fresh, TODAY));
    }

    @Test
    @DisplayName("should give a manual account the balance recorded by each month end and its current balance now")
    void balance_manualUsesRecordedBalances() {
        NavigableMap<LocalDate, BigDecimal> recorded = new TreeMap<>(Map.of(
                LocalDate.of(2023, 6, 15), new BigDecimal("100.00"),
                LocalDate.of(2024, 2, 1), new BigDecimal("200.00")));
        NetWorthBooks manualBooks = new NetWorthBooks(Map.of(), Map.of(1L, LocalDate.of(2022, 1, 1)), Map.of(1L, recorded), TODAY);
        Account manual = added(1, "INVESTMENT", true, "999.00", LocalDate.of(2020, 1, 1), BalanceMode.MANUAL);

        assertNull(manualBooks.balance(manual, LocalDate.of(2023, 5, 31)));
        assertEquals(0, new BigDecimal("100.00").compareTo(manualBooks.balance(manual, END_2023)));
        assertEquals(0, new BigDecimal("200.00").compareTo(manualBooks.balance(manual, LocalDate.of(2024, 2, 29))));
        assertEquals(0, new BigDecimal("999.00").compareTo(manualBooks.balance(manual, TODAY)));
        assertEquals(0, new BigDecimal("100.00").compareTo(manualBooks.rawBalance(manual, LocalDate.of(2023, 1, 31))));
    }

    @Test
    @DisplayName("should sign a manual debt's recorded balances like its current balance, so its story shows no false change")
    void rawBalance_manualDebtSignMatchesCurrent() {
        NavigableMap<LocalDate, BigDecimal> recorded = new TreeMap<>(Map.of(END_2023, new BigDecimal(FIVE_HUNDRED)));
        NetWorthBooks manualBooks = new NetWorthBooks(Map.of(), Map.of(), Map.of(1L, recorded), TODAY);
        Account loan = added(1, LOAN, false, MINUS_FIVE_HUNDRED, null, BalanceMode.MANUAL);

        assertEquals(0, new BigDecimal(MINUS_FIVE_HUNDRED).compareTo(manualBooks.rawBalance(loan, END_2023)));
    }
}
