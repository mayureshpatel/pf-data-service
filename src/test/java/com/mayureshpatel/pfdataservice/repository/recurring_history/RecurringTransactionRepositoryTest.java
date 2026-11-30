package com.mayureshpatel.pfdataservice.repository.recurring_history;

import com.mayureshpatel.pfdataservice.domain.transaction.RecurringTransaction;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.RecurringTransactionCreateRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.RecurringTransactionUpdateRequest;
import com.mayureshpatel.pfdataservice.repository.BaseRepositoryTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@Import(RecurringTransactionRepository.class)
@DisplayName("RecurringTransactionRepository Integration Tests (PostgreSQL)")
class RecurringTransactionRepositoryTest extends BaseRepositoryTest {

    @Autowired
    private RecurringTransactionRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    private static final Long USER_1 = 1L;
    private static final Long ACCOUNT_1 = 1L;
    private static final Long MERCHANT_AMAZON = 2L;

    @Nested
    @DisplayName("Find Operations")
    class FindTests {
        @Test
        @DisplayName("should find all recurring transactions")
        void shouldFindAll() {
            List<RecurringTransaction> result = repository.findAll();

            assertFalse(result.isEmpty());
            assertTrue(result.size() >= 2);
        }

        @Test
        @DisplayName("should find by user ID")
        void shouldFindByUserId() {
            List<RecurringTransaction> result = repository.findAllByUserId(USER_1);

            assertEquals(2, result.size());
            assertTrue(result.stream().allMatch(r -> r.getUserId().equals(USER_1)));
        }

        @Test
        @DisplayName("should find by ID")
        void shouldFindById() {
            List<RecurringTransaction> all = repository.findAllByUserId(USER_1);
            Long id = all.get(0).getId();

            Optional<RecurringTransaction> result = repository.findById(id);

            assertTrue(result.isPresent());
            assertEquals(id, result.get().getId());
        }
    }

    @Nested
    @DisplayName("Write Operations")
    class WriteTests {
        @Test
        @DisplayName("should insert a new recurring transaction")
        void shouldInsert() {
            RecurringTransactionCreateRequest request = RecurringTransactionCreateRequest.builder()
                    .accountId(ACCOUNT_1)
                    .merchantId(MERCHANT_AMAZON)
                    .amount(new BigDecimal("99.99"))
                    .frequency("MONTHLY")
                    .nextDate(LocalDate.now().plusMonths(1))
                    .active(true)
                    .build();

            int newId = repository.insert(request, USER_1);

            List<RecurringTransaction> all = repository.findAllByUserId(USER_1);
            assertEquals(3, all.size());
            RecurringTransaction inserted = repository.findById((long) newId).orElseThrow();
            assertEquals(0, new BigDecimal("99.99").compareTo(inserted.getAmount()));
            assertEquals("MONTHLY", inserted.getFrequency());
        }

        @Test
        @DisplayName("should update an existing recurring transaction")
        void shouldUpdate() {
            List<RecurringTransaction> all = repository.findAllByUserId(USER_1);
            RecurringTransaction existing = all.get(0);

            RecurringTransactionUpdateRequest request = RecurringTransactionUpdateRequest.builder()
                    .id(existing.getId())
                    .accountId(ACCOUNT_1)
                    .merchantId(MERCHANT_AMAZON)
                    .amount(new BigDecimal("150.00"))
                    .frequency("YEARLY")
                    .nextDate(LocalDate.now().plusYears(1))
                    .active(false)
                    .build();

            int rows = repository.update(request, USER_1);

            assertEquals(1, rows);
            RecurringTransaction updated = repository.findById(existing.getId()).orElseThrow();
            assertEquals(0, new BigDecimal("150.00").compareTo(updated.getAmount()));
            assertEquals("YEARLY", updated.getFrequency());
            assertFalse(updated.isActive());
        }

        @Test
        @DisplayName("should soft delete a recurring transaction")
        void shouldDelete() {
            List<RecurringTransaction> all = repository.findAllByUserId(USER_1);
            Long id = all.get(0).getId();

            int rows = repository.delete(id, USER_1);

            assertEquals(1, rows);
            assertTrue(repository.findById(id).isEmpty());
        }

        @Test
        @DisplayName("should throw error on deleteById")
        void shouldThrowOnDeleteById() {
            assertThrows(UnsupportedOperationException.class, () -> repository.deleteById(1L));
        }
    }

    @Nested
    @DisplayName("Status & Counts")
    class StatusTests {
        @Test
        @DisplayName("should count recurring transactions for an account")
        void shouldCountByAccountId() {
            long count = repository.countByAccountId(ACCOUNT_1);

            assertEquals(1, count);
        }

        @Test
        @DisplayName("should count zero recurring transactions for an account with none")
        void shouldCountByAccountIdZeroWhenNone() {
            long count = repository.countByAccountId(2L);

            assertEquals(0, count);
        }

        @Test
        @DisplayName("should exclude soft-deleted recurring transactions from the count")
        void shouldCountByAccountIdExcludingDeleted() {

            long countBeforeDelete = repository.countByAccountId(ACCOUNT_1);
            repository.delete(1L, USER_1);
            long countAfterDelete = repository.countByAccountId(ACCOUNT_1);

            assertEquals(1, countBeforeDelete);
            assertEquals(0, countAfterDelete);
        }
    }

    @Nested
    @DisplayName("merchant usage")
    class MerchantUsageTests {

        @Test
        @DisplayName("should count the user's undeleted items that use the merchant, paused ones included")
        void shouldCountUndeletedUse() {
            jdbcClient.sql("update recurring_transactions set active = false where id = 2").update();
            jdbcClient.sql("update recurring_transactions set deleted_at = now() where id = 1").update();

            assertEquals(1L, repository.countActiveByMerchantId(3L, USER_1));
            assertEquals(0L, repository.countActiveByMerchantId(MERCHANT_AMAZON, USER_1));
            assertEquals(0L, repository.countActiveByMerchantId(3L, 2L));
        }

        @Test
        @DisplayName("should purge deleted rows so the merchant can then be deleted")
        void shouldPurgeDeletedRowsSoMerchantCanBeDeleted() {
            jdbcClient.sql("update recurring_transactions set deleted_at = now() where id = 1").update();

            int purged = repository.purgeDeletedByMerchantId(MERCHANT_AMAZON, USER_1);
            int merchantsDeleted = jdbcClient.sql("delete from merchants where id = :id").param("id", MERCHANT_AMAZON).update();

            assertEquals(1, purged);
            assertEquals(1, merchantsDeleted);
        }

        @Test
        @DisplayName("should leave active items alone when purging")
        void shouldNotPurgeActiveItems() {
            assertEquals(0, repository.purgeDeletedByMerchantId(3L, USER_1));
            assertEquals(1L, repository.countActiveByMerchantId(3L, USER_1));
        }
    }

    @Nested
    @DisplayName("findRecentChargesByRecurringId")
    class FindRecentChargesTests {

        private static final String EXPENSE = "EXPENSE";
        private static final Long RECURRING_AMAZON = 1L;
        private static final String TXN_INSERT = """
                insert into transactions (account_id, merchant_id, amount, date, description, type)
                values (:accountId, :merchantId, :amount, :date::timestamptz, :description, :type)
                """;

        private void insertCharge(long accountId, Long merchantId, String amount, String date, String description, String type) {
            jdbcClient.sql(TXN_INSERT)
                    .param("accountId", accountId)
                    .param("merchantId", merchantId)
                    .param("amount", new java.math.BigDecimal(amount))
                    .param("date", date)
                    .param("description", description)
                    .param("type", type)
                    .update();
        }

        private void insertLink(String description, String normalized) {
            jdbcClient.sql("""
                    insert into merchant_description_links (user_id, merchant_id, description, normalized_description)
                    values (1, :merchantId, :description, :normalized)
                    """)
                    .param("merchantId", MERCHANT_AMAZON)
                    .param("description", description)
                    .param("normalized", normalized)
                    .update();
        }

        private List<com.mayureshpatel.pfdataservice.domain.transaction.RecurringCharge> chargesOfAmazonItem() {
            return repository.findRecentChargesByRecurringId(USER_1).getOrDefault(RECURRING_AMAZON, List.of());
        }

        @Test
        @DisplayName("should match charges through the merchant id")
        void shouldMatchThroughMerchantId() {
            insertCharge(ACCOUNT_1, MERCHANT_AMAZON, "15.99", "2026-09-01T12:00:00Z", "AMAZON PRIME", EXPENSE);

            assertEquals(1, chargesOfAmazonItem().size());
            assertEquals(0, new java.math.BigDecimal("15.99").compareTo(chargesOfAmazonItem().get(0).amount()));
        }

        @Test
        @DisplayName("should match charges through a linked description folded for case and spacing")
        void shouldMatchThroughLinkedDescription() {
            insertLink("AMZN MKTP", "amzn mktp");
            insertCharge(ACCOUNT_1, null, "9.50", "2026-09-02T12:00:00Z", "  AMZN   mktp\t", EXPENSE);

            assertEquals(1, chargesOfAmazonItem().size());
        }

        @Test
        @DisplayName("should ignore soft-deleted, income and another user's transactions")
        void shouldIgnoreNonMatching() {
            insertLink("AMZN MKTP", "amzn mktp");
            insertCharge(ACCOUNT_1, MERCHANT_AMAZON, "1.00", "2026-09-03T12:00:00Z", "deleted", EXPENSE);
            jdbcClient.sql("update transactions set deleted_at = now() where description = 'deleted'").update();
            insertCharge(ACCOUNT_1, MERCHANT_AMAZON, "2.00", "2026-09-04T12:00:00Z", "refund", "INCOME");
            insertCharge(4L, null, "3.00", "2026-09-05T12:00:00Z", "AMZN MKTP", EXPENSE);

            assertTrue(chargesOfAmazonItem().isEmpty());
        }

        @Test
        @DisplayName("should ignore charges older than the three-year lookback")
        void shouldIgnoreChargesOlderThanTheLookback() {
            insertCharge(ACCOUNT_1, MERCHANT_AMAZON, "5.00", java.time.OffsetDateTime.now().minusYears(4).toString(), "OLD", EXPENSE);
            insertCharge(ACCOUNT_1, MERCHANT_AMAZON, "6.00", java.time.OffsetDateTime.now().minusMonths(2).toString(), "RECENT", EXPENSE);

            var charges = chargesOfAmazonItem();

            assertEquals(1, charges.size());
            assertEquals(0, new java.math.BigDecimal("6.00").compareTo(charges.get(0).amount()));
        }

        @Test
        @DisplayName("should return at most 300 newest first per item, enough for unrelated purchases beside a year of weekly charges")
        void shouldCapAtThreeHundredNewestFirst() {
            java.time.LocalDate first = java.time.LocalDate.of(2026, 1, 1);
            for (int week = 0; week < 305; week++) {
                insertCharge(ACCOUNT_1, MERCHANT_AMAZON, "5.00", first.plusWeeks(week) + "T12:00:00Z", "AMAZON", EXPENSE);
            }

            var charges = chargesOfAmazonItem();

            assertEquals(300, charges.size());
            assertTrue(charges.get(0).date().isAfter(charges.get(299).date()));
        }

        @Test
        @DisplayName("should return no entry for an item without matching charges")
        void shouldReturnNothingForUnmatchedItem() {
            assertNull(repository.findRecentChargesByRecurringId(USER_1).get(RECURRING_AMAZON));
        }

        @Test
        @DisplayName("should return paused items from findAllByUserId")
        void shouldReturnPausedFromFindAll() {
            jdbcClient.sql("update recurring_transactions set active = false where id = :id").param("id", RECURRING_AMAZON).update();

            assertEquals(2, repository.findAllByUserId(USER_1).size());
        }
    }
}
