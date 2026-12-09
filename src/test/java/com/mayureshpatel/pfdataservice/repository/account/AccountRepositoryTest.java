package com.mayureshpatel.pfdataservice.repository.account;

import static org.junit.jupiter.api.Assertions.assertNull;
import java.time.LocalDate;
import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.domain.account.BalanceMode;
import com.mayureshpatel.pfdataservice.dto.account.AccountCreateRequest;
import com.mayureshpatel.pfdataservice.dto.account.AccountUpdateRequest;
import com.mayureshpatel.pfdataservice.repository.BaseRepositoryTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@Import(AccountRepository.class)
@DisplayName("AccountRepository Integration Tests (PostgreSQL)")
class AccountRepositoryTest extends BaseRepositoryTest {
    private static final String TYPE_INVESTMENT = "INVESTMENT";
    private static final String MODE_MANUAL = "MANUAL";

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private org.springframework.jdbc.core.simple.JdbcClient jdbcClient;

    private static final Long USER_1 = 1L;
    private static final String CURRENCY_USD = "USD";
    private static final Long USER_2 = 2L;
    private static final Long ACCOUNT_1 = 1L;

    @Nested
    @DisplayName("Find Operations")
    class FindTests {
        @Test
        @DisplayName("should find all active accounts")
        void shouldFindAll() {
            List<Account> accounts = accountRepository.findAll();

            assertFalse(accounts.isEmpty());
            assertTrue(accounts.size() >= 4);
        }

        @Test
        @DisplayName("should find account by ID")
        void shouldFindById() {
            Optional<Account> account = accountRepository.findById(ACCOUNT_1);

            assertTrue(account.isPresent());
            assertEquals("Main Checking", account.get().getName());
        }

        @Test
        @DisplayName("should find all accounts for a specific user")
        void shouldFindAllByUserId() {
            List<Account> accounts = accountRepository.findAllByUserId(USER_1);

            assertEquals(3, accounts.size());
            assertTrue(accounts.stream().allMatch(a -> a.getUserId().equals(USER_1)));
        }

        @Test
        @DisplayName("should find account by ID and User ID")
        void shouldFindByIdAndUserId() {
            Optional<Account> account = accountRepository.findByIdAndUserId(ACCOUNT_1, USER_1);

            assertTrue(account.isPresent());
            assertEquals(USER_1, account.get().getUserId());
        }

        @Test
        @DisplayName("should return empty if account ID exists but belongs to another user")
        void shouldNotFindByWrongUser() {
            Optional<Account> account = accountRepository.findByIdAndUserId(ACCOUNT_1, USER_2);

            assertTrue(account.isEmpty());
        }
    }

    @Nested
    @DisplayName("Write Operations")
    class WriteTests {
        @Test
        @DisplayName("should insert a new account")
        void shouldInsert() {
            AccountCreateRequest request = AccountCreateRequest.builder()
                    .name("New Savings")
                    .type("SAVINGS")
                    .startingBalance(new BigDecimal("100.00"))
                    .currencyCode(CURRENCY_USD)
                    .bankName("Test Bank")
                    .build();

            int newId = accountRepository.insert(USER_1, request);

            long count = accountRepository.count();
            assertEquals(5, count);
            Account inserted = accountRepository.findById((long) newId).orElseThrow();
            assertEquals("New Savings", inserted.getName());
            assertEquals(USER_1, inserted.getUserId());
        }

        @Test
        @DisplayName("should round-trip balanceMode on insert and update, defaulting to DERIVED")
        void shouldRoundTripBalanceMode() {
            AccountCreateRequest manual = AccountCreateRequest.builder()
                    .name("Brokerage")
                    .type(TYPE_INVESTMENT)
                    .startingBalance(new BigDecimal("500.00"))
                    .currencyCode(CURRENCY_USD)
                    .balanceMode(MODE_MANUAL)
                    .build();
            AccountCreateRequest derived = manual.toBuilder().name("Plain").balanceMode(null).build();

            int manualId = accountRepository.insert(USER_1, manual);
            int derivedId = accountRepository.insert(USER_1, derived);

            Account insertedManual = accountRepository.findById((long) manualId).orElseThrow();
            assertEquals(BalanceMode.MANUAL, insertedManual.getBalanceMode());
            assertTrue(insertedManual.isManualBalance());
            assertEquals(BalanceMode.DERIVED, accountRepository.findById((long) derivedId).orElseThrow().getBalanceMode());

            Account before = accountRepository.findById((long) derivedId).orElseThrow();
            AccountUpdateRequest flip = AccountUpdateRequest.builder()
                    .id((long) derivedId).name("Plain").type(TYPE_INVESTMENT).currencyCode(CURRENCY_USD)
                    .balanceMode(MODE_MANUAL).version(before.getVersion()).build();
            assertEquals(1, accountRepository.update(USER_1, flip));
            Account flipped = accountRepository.findById((long) derivedId).orElseThrow();
            assertEquals(BalanceMode.MANUAL, flipped.getBalanceMode());
            AccountUpdateRequest keep = flip.toBuilder().balanceMode(null).version(flipped.getVersion()).build();
            assertEquals(1, accountRepository.update(USER_1, keep));
            assertEquals(BalanceMode.MANUAL, accountRepository.findById((long) derivedId).orElseThrow().getBalanceMode());
        }

        @Test
        @DisplayName("should compute moneyIn in the list query from contributions less transfers out and expenses")
        void shouldComputeMoneyIn() {
            int manualId = accountRepository.insert(USER_1, AccountCreateRequest.builder()
                    .name("Brokerage").type(TYPE_INVESTMENT).startingBalance(new BigDecimal("1000.00"))
                    .startingBalance(BigDecimal.ZERO).currencyCode(CURRENCY_USD).balanceMode(MODE_MANUAL).build());
            insertTransaction(manualId, "CONTRIBUTION", "500.00", false);
            insertTransaction(manualId, "CONTRIBUTION", "500.00", false);
            insertTransaction(manualId, "EMPLOYER_CONTRIBUTION", "300.00", false);
            insertTransaction(manualId, "EARNINGS", "4.00", false);
            insertTransaction(manualId, "TRANSFER_OUT", "200.00", false);
            insertTransaction(manualId, "CONTRIBUTION", "9999.00", true);
            int emptyId = accountRepository.insert(USER_1, AccountCreateRequest.builder()
                    .name("Empty").type(TYPE_INVESTMENT).startingBalance(BigDecimal.ZERO).currencyCode(CURRENCY_USD).balanceMode(MODE_MANUAL).build());

            List<Account> accounts = accountRepository.findAllByUserId(USER_1);

            Account manual = accounts.stream().filter(a -> a.getId() == manualId).findFirst().orElseThrow();
            assertEquals(0, new BigDecimal("800.00").compareTo(manual.getMoneyIn()));
            Account empty = accounts.stream().filter(a -> a.getId() == emptyId).findFirst().orElseThrow();
            assertEquals(0, BigDecimal.ZERO.compareTo(empty.getMoneyIn()));
        }

        @Test
        @DisplayName("should count an account's live transactions in the list query")
        void shouldCountLiveTransactions() {
            int busyId = accountRepository.insert(USER_1, AccountCreateRequest.builder()
                    .name("Busy").type(TYPE_INVESTMENT).startingBalance(BigDecimal.ZERO).currencyCode(CURRENCY_USD).build());
            int quietId = accountRepository.insert(USER_1, AccountCreateRequest.builder()
                    .name("Quiet").type(TYPE_INVESTMENT).startingBalance(BigDecimal.ZERO).currencyCode(CURRENCY_USD).build());
            insertTransaction(busyId, "EXPENSE", "5.00", false);
            insertTransaction(busyId, "EXPENSE", "6.00", false);
            insertTransaction(busyId, "EXPENSE", "7.00", true);

            List<Account> accounts = accountRepository.findAllByUserId(USER_1);

            assertEquals(2L, accounts.stream().filter(a -> a.getId() == busyId).findFirst().orElseThrow().getTransactionCount());
            assertEquals(0L, accounts.stream().filter(a -> a.getId() == quietId).findFirst().orElseThrow().getTransactionCount());
        }

        @Test
        @DisplayName("should leave moneyIn null for a derived account")
        void shouldLeaveMoneyInNullForDerived() {
            List<Account> accounts = accountRepository.findAllByUserId(USER_1);

            assertTrue(accounts.stream().noneMatch(Account::isManualBalance));
            assertTrue(accounts.stream().allMatch(a -> a.getMoneyIn() == null));
        }

        @Test
        @DisplayName("should load the latest recorded balance in the list query, null when there is none")
        void shouldLoadLatestRecordedBalance() {
            int withHistory = accountRepository.insert(USER_1, AccountCreateRequest.builder()
                    .name("History").type(TYPE_INVESTMENT).startingBalance(BigDecimal.ZERO).currencyCode(CURRENCY_USD).balanceMode(MODE_MANUAL).build());
            int withoutHistory = accountRepository.insert(USER_1, AccountCreateRequest.builder()
                    .name("None").type(TYPE_INVESTMENT).startingBalance(BigDecimal.ZERO).currencyCode(CURRENCY_USD).balanceMode(MODE_MANUAL).build());
            jdbcClient.sql("insert into account_snapshots (account_id, snapshot_date, balance) values (:a, :d, :b)")
                    .param("a", withHistory).param("d", java.time.LocalDate.of(2026, 1, 1)).param("b", new BigDecimal("900.00")).update();
            jdbcClient.sql("insert into account_snapshots (account_id, snapshot_date, balance) values (:a, :d, :b)")
                    .param("a", withHistory).param("d", java.time.LocalDate.of(2026, 2, 1)).param("b", new BigDecimal("1000.00")).update();

            List<Account> accounts = accountRepository.findAllByUserId(USER_1);

            Account with = accounts.stream().filter(a -> a.getId() == withHistory).findFirst().orElseThrow();
            assertEquals(0, new BigDecimal("1000.00").compareTo(with.getLatestRecordedBalance()));
            Account without = accounts.stream().filter(a -> a.getId() == withoutHistory).findFirst().orElseThrow();
            assertNull(without.getLatestRecordedBalance());
        }

        private void insertTransaction(int accountId, String type, String amount, boolean deleted) {
            jdbcClient.sql("""
                            insert into transactions (account_id, amount, date, description, type, deleted_at)
                            values (:a, :amt, now(), 'seed', :t, case when :del then now() else null end)
                            """)
                    .param("a", accountId).param("amt", new BigDecimal(amount))
                    .param("t", type).param("del", deleted).update();
        }

        @Test
        @DisplayName("should update an existing account with optimistic locking")
        void shouldUpdate() {
            Account account = accountRepository.findById(ACCOUNT_1).orElseThrow();
            AccountUpdateRequest request = AccountUpdateRequest.builder()
                    .id(ACCOUNT_1)
                    .name("Updated Name")
                    .type("CHECKING")
                    .currencyCode(CURRENCY_USD)
                    .bankName("New Bank")
                    .version(account.getVersion())
                    .build();

            int rows = accountRepository.update(USER_1, request);

            assertEquals(1, rows);
            Account updated = accountRepository.findById(ACCOUNT_1).orElseThrow();
            assertEquals("Updated Name", updated.getName());
            assertEquals(account.getVersion() + 1, updated.getVersion());
        }

        @Test
        @DisplayName("should fail update if version mismatch")
        void shouldFailUpdateOnVersionMismatch() {
            AccountUpdateRequest request = AccountUpdateRequest.builder()
                    .id(ACCOUNT_1)
                    .name("Fail")
                    .type("CHECKING")
                    .currencyCode(CURRENCY_USD)
                    .version(999L)
                    .build();

            int rows = accountRepository.update(USER_1, request);

            assertEquals(0, rows);
        }

        @Test
        @DisplayName("should fail update if UserID mismatch")
        void shouldFailUpdateOnUserMismatch() {
            Account account = accountRepository.findById(ACCOUNT_1).orElseThrow();
            AccountUpdateRequest request = AccountUpdateRequest.builder()
                    .id(ACCOUNT_1)
                    .name("Fail")
                    .type("CHECKING")
                    .currencyCode(CURRENCY_USD)
                    .version(account.getVersion())
                    .build();

            int rows = accountRepository.update(USER_2, request);

            assertEquals(0, rows);
        }

        @Test
        @DisplayName("should soft delete an account")
        void shouldDelete() {
            int rows = accountRepository.deleteById(ACCOUNT_1, USER_1);

            assertEquals(1, rows);
            Optional<Account> deleted = accountRepository.findById(ACCOUNT_1);
            assertTrue(deleted.isEmpty());
        }
    }

    @Nested
    @DisplayName("Balance Operations")
    class BalanceTests {
        @Test
        @DisplayName("should update balance explicitly")
        void shouldUpdateBalance() {
            Account account = accountRepository.findById(ACCOUNT_1).orElseThrow();

            int rows = accountRepository.updateBalance(USER_1, ACCOUNT_1, new BigDecimal("999.99"), account.getVersion());

            assertEquals(1, rows);
            Account updated = accountRepository.findById(ACCOUNT_1).orElseThrow();
            assertEquals(0, new BigDecimal("999.99").compareTo(updated.getCurrentBalance()));
            assertEquals(account.getVersion() + 1, updated.getVersion());
        }

        @Test
        @DisplayName("should reconcile balance with optimistic locking")
        void shouldReconcile() {
            Account account = accountRepository.findById(ACCOUNT_1).orElseThrow();

            int rows = accountRepository.reconcile(USER_1, ACCOUNT_1, new BigDecimal("1234.56"), account.getVersion());

            assertEquals(1, rows);
            Account updated = accountRepository.findById(ACCOUNT_1).orElseThrow();
            assertEquals(0, new BigDecimal("1234.56").compareTo(updated.getCurrentBalance()));
            assertEquals(account.getVersion() + 1, updated.getVersion());
        }

        @Test
        @DisplayName("should fail reconcile if version mismatch")
        void shouldFailReconcileOnVersionMismatch() {
            assertThrows(OptimisticLockingFailureException.class, () -> 
                accountRepository.reconcile(USER_1, ACCOUNT_1, BigDecimal.TEN, 999L)
            );
        }

        @Test
        @DisplayName("should fail reconcile if UserID mismatch")
        void shouldFailReconcileOnUserMismatch() {
            Account account = accountRepository.findById(ACCOUNT_1).orElseThrow();
            assertThrows(OptimisticLockingFailureException.class, () -> 
                accountRepository.reconcile(USER_2, ACCOUNT_1, BigDecimal.TEN, account.getVersion())
            );
        }
    }

    @Test
    @DisplayName("should count active accounts")
    void shouldCount() {
        long count = accountRepository.count();

        assertEquals(4, count);
    }

    @Test
    @DisplayName("should round-trip the opening date on insert and update, and let it be cleared")
    void shouldRoundTripOpenedOn() {
        long id = accountRepository.insert(USER_1, AccountCreateRequest.builder()
                .name("Old loan").type("SAVINGS").startingBalance(BigDecimal.ZERO).currencyCode("USD")
                .openedOn(LocalDate.of(2015, 1, 1)).build());
        Account inserted = accountRepository.findById(id).orElseThrow();
        assertEquals(LocalDate.of(2015, 1, 1), inserted.getOpenedOn());

        accountRepository.update(USER_1, AccountUpdateRequest.builder()
                .id(id).name("Old loan").type("SAVINGS").currencyCode("USD").version(inserted.getVersion()).build());

        assertNull(accountRepository.findById(id).orElseThrow().getOpenedOn());
    }
}
