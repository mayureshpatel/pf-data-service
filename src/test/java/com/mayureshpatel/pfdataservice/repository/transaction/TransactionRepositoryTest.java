package com.mayureshpatel.pfdataservice.repository.transaction;

import com.mayureshpatel.pfdataservice.dto.transaction.DescriptionAmountDto;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionDescriptionDto;
import com.mayureshpatel.pfdataservice.domain.category.Category;
import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionCreateRequest;
import com.mayureshpatel.pfdataservice.dto.category.CategoryBreakdownDto;
import com.mayureshpatel.pfdataservice.dto.transaction.CategoryTransactionsDto;
import com.mayureshpatel.pfdataservice.repository.BaseRepositoryTest;
import com.mayureshpatel.pfdataservice.repository.transaction.specification.TransactionSpecification;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

@Import({TransactionRepository.class, TransactionReportRepository.class, TransactionDescriptionRepository.class})
@DisplayName("TransactionRepository Integration Tests (PostgreSQL)")
class TransactionRepositoryTest extends BaseRepositoryTest {

    private static final String PARAM_USER_ID = "userId";
    private static final String SOFT_DELETE_SQL = "update transactions set deleted_at = now() where id = :id";
    private static final String PARAM_ACCOUNT_ID = "accountId";

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private TransactionDescriptionRepository transactionDescriptionRepository;

    @Autowired
    private TransactionReportRepository transactionReportRepository;

    @Autowired
    private JdbcClient jdbcClient;

    private static final Long USER_ID = 1L;
    private static final String AMOUNT = "42.00";
    private static final String PARAM_DESCRIPTION = "description";
    private static final String PARAM_DATE = "date";
    private static final String PARAM_AMOUNT = "amount";

    @Nested
    @DisplayName("Dynamic Filtering (Specification)")
    class FilterTests {
        @Test
        @DisplayName("should filter by type and user")
        void shouldFilterByType() {
            TransactionSpecification.TransactionFilter filter = new TransactionSpecification.TransactionFilter(
                    null, TransactionType.INCOME, null, null, null, null, null, null, null, null
            );

            Page<Transaction> result = transactionRepository.findAll(
                    TransactionSpecification.withFilter(USER_ID, filter), PageRequest.of(0, 10)
            );

            assertFalse(result.isEmpty());
            assertTrue(result.getContent().stream().allMatch(t -> t.getType() == TransactionType.INCOME));
        }

        @Test
        @DisplayName("PF-961: should filter by category id, including a parent's subcategories")
        void shouldFilterByCategoryId() {
            TransactionSpecification.TransactionFilter rent = new TransactionSpecification.TransactionFilter(
                    null, null, null, null, null, null, null, null, null, null, 6L
            );
            TransactionSpecification.TransactionFilter housing = new TransactionSpecification.TransactionFilter(
                    null, null, null, null, null, null, null, null, null, null, 1L
            );

            Page<Transaction> rentResult = transactionRepository.findAll(
                    TransactionSpecification.withFilter(USER_ID, rent), PageRequest.of(0, 500)
            );
            Page<Transaction> housingResult = transactionRepository.findAll(
                    TransactionSpecification.withFilter(USER_ID, housing), PageRequest.of(0, 500)
            );

            assertFalse(rentResult.isEmpty());
            assertTrue(rentResult.getContent().stream().allMatch(t -> Long.valueOf(6L).equals(t.getCategory().getId())));
            assertEquals(rentResult.getTotalElements(), housingResult.getTotalElements(),
                    "housing has no transactions of its own, so its group is rent's transactions");
            assertTrue(housingResult.getContent().stream().noneMatch(t -> Long.valueOf(7L).equals(t.getCategory().getId())));
        }

        @Test
        @DisplayName("should filter by amount range")
        void shouldFilterByAmount() {
            TransactionSpecification.TransactionFilter filter = new TransactionSpecification.TransactionFilter(
                    null, null, null, null, null, new BigDecimal("1000.00"), new BigDecimal("2000.00"), null, null, null
            );

            Page<Transaction> result = transactionRepository.findAll(
                    TransactionSpecification.withFilter(USER_ID, filter), PageRequest.of(0, 10)
            );

            assertFalse(result.isEmpty());
            assertTrue(result.getContent().stream().allMatch(t -> 
                t.getAmount().compareTo(new BigDecimal("1000.00")) >= 0 && 
                t.getAmount().compareTo(new BigDecimal("2000.00")) <= 0
            ));
        }

        @Test
        @DisplayName("should filter by an inclusive start/end date range")
        void shouldFilterByDateRange() {
            TransactionSpecification.TransactionFilter filter = new TransactionSpecification.TransactionFilter(
                    null, null, null, null, null, null, null,
                    LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 3), null
            );

            Page<Transaction> result = transactionRepository.findAll(
                    TransactionSpecification.withFilter(USER_ID, filter), PageRequest.of(0, 10)
            );

            List<Long> ids = result.getContent().stream().map(Transaction::getId).toList();
            assertTrue(ids.containsAll(List.of(1000L, 1001L, 1002L)),
                    "expected all three transactions on or between the start and end dates, including " +
                    "1002 which falls later in the day on the end date itself -- got: " + ids);
        }

        @Test
        @DisplayName("should exclude transactions outside the date range")
        void shouldExcludeTransactionsOutsideDateRange() {
            TransactionSpecification.TransactionFilter filter = new TransactionSpecification.TransactionFilter(
                    null, null, null, null, null, null, null,
                    LocalDate.of(2026, 3, 2), LocalDate.of(2026, 3, 2), null
            );

            Page<Transaction> result = transactionRepository.findAll(
                    TransactionSpecification.withFilter(USER_ID, filter), PageRequest.of(0, 10)
            );

            List<Long> ids = result.getContent().stream().map(Transaction::getId).toList();
            assertTrue(ids.contains(1001L));
            assertFalse(ids.contains(1000L));
            assertFalse(ids.contains(1002L));
        }

        @Test
        @DisplayName("should filter by category name substring, case-insensitively")
        void shouldFilterByCategoryName() {
            TransactionSpecification.TransactionFilter filter = new TransactionSpecification.TransactionFilter(
                    null, null, null, "gas", null, null, null, null, null, null
            );

            Page<Transaction> result = transactionRepository.findAll(
                    TransactionSpecification.withFilter(USER_ID, filter), PageRequest.of(0, 10)
            );

            assertEquals(1, result.getTotalElements());
            assertEquals(1001L, result.getContent().get(0).getId());
        }

        @Test
        @DisplayName("should treat the literal string \"null\" as a sentinel for uncategorized transactions")
        void shouldFilterByNullCategorySentinel() {
            TransactionSpecification.TransactionFilter filter = new TransactionSpecification.TransactionFilter(
                    null, null, null, "null", null, null, null, null, null, null
            );

            Page<Transaction> result = transactionRepository.findAll(
                    TransactionSpecification.withFilter(USER_ID, filter), PageRequest.of(0, 10)
            );

            assertTrue(result.getContent().stream().anyMatch(t -> t.getId().equals(1002L)));
            assertTrue(result.getContent().stream().allMatch(t -> t.getCategory() == null));
        }

        @Test
        @DisplayName("should filter by description substring, case-insensitively")
        void shouldFilterByDescription() {
            TransactionSpecification.TransactionFilter filter = new TransactionSpecification.TransactionFilter(
                    null, null, "morning", null, null, null, null, null, null, null
            );

            Page<Transaction> result = transactionRepository.findAll(
                    TransactionSpecification.withFilter(USER_ID, filter), PageRequest.of(0, 10)
            );

            assertEquals(1, result.getTotalElements());
            assertEquals("Morning Coffee", result.getContent().get(0).getDescription());
        }

        @Test
        @DisplayName("should filter by merchant clean name substring, case-insensitively")
        void shouldFilterByMerchantCleanName() {
            TransactionSpecification.TransactionFilter filter = new TransactionSpecification.TransactionFilter(
                    null, null, null, null, "whole", null, null, null, null, null
            );

            Page<Transaction> result = transactionRepository.findAll(
                    TransactionSpecification.withFilter(USER_ID, filter), PageRequest.of(0, 50)
            );

            assertFalse(result.getContent().isEmpty());
            assertTrue(result.getContent().stream()
                    .allMatch(t -> t.getMerchant() != null && "Whole Foods".equals(t.getMerchant().getName())));
        }

        @Test
        @DisplayName("should filter by account id")
        void shouldFilterByAccountId() {
            TransactionSpecification.TransactionFilter filter = new TransactionSpecification.TransactionFilter(
                    3L, null, null, null, null, null, null, null, null, null
            );

            Page<Transaction> result = transactionRepository.findAll(
                    TransactionSpecification.withFilter(USER_ID, filter), PageRequest.of(0, 10)
            );

            assertEquals(1, result.getTotalElements());
            assertEquals(1001L, result.getContent().get(0).getId());
        }

        @Test
        @DisplayName("PF-308: should filter by tag id")
        void shouldFilterByTagId() {
            TransactionSpecification.TransactionFilter filter = new TransactionSpecification.TransactionFilter(
                    null, null, null, null, null, null, null, null, null, 1L
            );

            Page<Transaction> result = transactionRepository.findAll(
                    TransactionSpecification.withFilter(USER_ID, filter), PageRequest.of(0, 10)
            );

            assertEquals(1, result.getTotalElements());
            assertEquals(1001L, result.getContent().get(0).getId());
        }

        @Test
        @DisplayName("PF-308: a tag filter should not duplicate a transaction that also carries "
                + "other tags -- EXISTS, not a JOIN that could multiply rows")
        void shouldNotDuplicateRowsWhenTransactionHasMultipleTags() {
            jdbcClient.sql("insert into tags (id, user_id, name) values (999, :userId, 'Second Tag')")
                    .param(PARAM_USER_ID, USER_ID)
                    .update();
            jdbcClient.sql("insert into transaction_tags (transaction_id, tag_id) values (1001, 999)")
                    .update();

            TransactionSpecification.TransactionFilter filter = new TransactionSpecification.TransactionFilter(
                    null, null, null, null, null, null, null, null, null, 1L
            );

            Page<Transaction> result = transactionRepository.findAll(
                    TransactionSpecification.withFilter(USER_ID, filter), PageRequest.of(0, 10)
            );

            assertEquals(1, result.getTotalElements());
        }

        @Test
        @DisplayName("PF-308: results should include each transaction's assigned tags")
        void shouldIncludeTagsInResults() {
            TransactionSpecification.TransactionFilter filter = new TransactionSpecification.TransactionFilter(
                    3L, null, null, null, null, null, null, null, null, null
            );

            Page<Transaction> result = transactionRepository.findAll(
                    TransactionSpecification.withFilter(USER_ID, filter), PageRequest.of(0, 10)
            );

            Transaction transaction = result.getContent().get(0);
            assertNotNull(transaction.getTags());
            assertTrue(transaction.getTags().stream().anyMatch(t -> t.getId().equals(1L)));
        }

        @Test
        @DisplayName("PF-308: a transaction with no assigned tags should return an empty list, not null")
        void shouldReturnEmptyTagsListWhenNoneAssigned() {
            TransactionSpecification.TransactionFilter filter = new TransactionSpecification.TransactionFilter(
                    1L, null, null, null, null, null, null, null, null, null
            );

            Page<Transaction> result = transactionRepository.findAll(
                    TransactionSpecification.withFilter(USER_ID, filter), PageRequest.of(0, 10)
            );

            Transaction transaction1000 = result.getContent().stream()
                    .filter(t -> t.getId().equals(1000L))
                    .findFirst().orElseThrow();
            assertNotNull(transaction1000.getTags());
            assertTrue(transaction1000.getTags().isEmpty());
        }

        @Test
        @DisplayName("should expand the TRANSFER pseudo-type into an IN clause matching all transfer directions")
        void shouldExpandTransferTypeToInClause() {
            Transaction t1000 = transactionRepository.findById(1000L, USER_ID).orElseThrow();
            Transaction t1002 = transactionRepository.findById(1002L, USER_ID).orElseThrow();
            transactionRepository.update(USER_ID, t1000.toBuilder().type(TransactionType.TRANSFER_OUT).build());
            transactionRepository.update(USER_ID, t1002.toBuilder().type(TransactionType.TRANSFER_IN).build());

            TransactionSpecification.TransactionFilter filter = new TransactionSpecification.TransactionFilter(
                    null, TransactionType.TRANSFER, null, null, null, null, null, null, null, null
            );

            Page<Transaction> result = transactionRepository.findAll(
                    TransactionSpecification.withFilter(USER_ID, filter), PageRequest.of(0, 10)
            );

            List<Long> ids = result.getContent().stream().map(Transaction::getId).toList();
            assertTrue(ids.contains(1000L));
            assertTrue(ids.contains(1002L));
        }

        @Test
        @DisplayName("should cap page content at the requested page size even when more rows match")
        void shouldRespectPageSize() {
            Page<Transaction> result = transactionRepository.findAll(
                    TransactionSpecification.withFilter(USER_ID, new TransactionSpecification.TransactionFilter(
                            null, null, null, null, null, null, null, null, null, null)),
                    PageRequest.of(0, 5)
            );

            assertEquals(5, result.getContent().size());
            assertTrue(result.getTotalElements() > 5);
        }

        @Test
        @DisplayName("should return distinct, non-overlapping content across consecutive pages")
        void shouldPaginateAcrossPages() {
            TransactionSpecification.FilterResult spec = TransactionSpecification.withFilter(
                    USER_ID, new TransactionSpecification.TransactionFilter(
                            null, null, null, null, null, null, null, null, null, null));

            Page<Transaction> page0 = transactionRepository.findAll(spec, PageRequest.of(0, 10));
            Page<Transaction> page1 = transactionRepository.findAll(spec, PageRequest.of(1, 10));

            List<Long> page0Ids = page0.getContent().stream().map(Transaction::getId).toList();
            List<Long> page1Ids = page1.getContent().stream().map(Transaction::getId).toList();
            assertEquals(10, page0Ids.size());
            assertEquals(10, page1Ids.size());
            assertTrue(page0Ids.stream().noneMatch(page1Ids::contains),
                    "consecutive pages must not overlap");
            assertEquals(page0.getTotalElements(), page1.getTotalElements(),
                    "total element count must be stable across pages of the same filter");
        }

        private static Stream<Arguments> everySortOption() {
            Stream<Arguments> sorted = Stream.of(PARAM_DATE, PARAM_DESCRIPTION, "merchant.name", "category.name", PARAM_AMOUNT,
                            "type", "account.name")
                    .flatMap(property -> Stream.of(Sort.Direction.values())
                            .map(direction -> Arguments.of(Sort.by(direction, property))));
            return Stream.concat(Stream.of(Arguments.of(Sort.unsorted())), sorted);
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("everySortOption")
        @DisplayName("PF-1048: should show each tied row on exactly one page, in a fixed order")
        void shouldShowTiedRowsOnExactlyOnePage(Sort sort) {
            jdbcClient.sql("""
                    insert into transactions (account_id, category_id, amount, date, description, type)
                    select 1, 2, 10.00, '2026-03-05T00:00:00Z', 'paging tie', 'EXPENSE'
                    from generate_series(1, 60)
                    """).update();
            TransactionSpecification.FilterResult spec = TransactionSpecification.withFilter(
                    USER_ID, new TransactionSpecification.TransactionFilter(
                            null, null, "paging tie", null, null, null, null, null, null, null));
            boolean oldestFirst = sort.equals(Sort.by(Sort.Direction.ASC, PARAM_DATE));
            List<Long> expected = jdbcClient.sql("select id from transactions where description = 'paging tie' order by id "
                            + (oldestFirst ? "asc" : "desc"))
                    .query(Long.class)
                    .list();

            List<Long> paged = IntStream.range(0, 9)
                    .mapToObj(page -> transactionRepository.findAll(spec, PageRequest.of(page, 7, sort)))
                    .flatMap(page -> page.getContent().stream())
                    .map(Transaction::getId)
                    .toList();

            assertEquals(60, expected.size());
            assertEquals(expected, paged);
        }

        @Test
        @DisplayName("should exclude soft-deleted transactions from dynamic query results")
        void shouldExcludeSoftDeletedTransactions() {
            jdbcClient.sql("UPDATE transactions SET deleted_at = NOW() WHERE id = :id")
                    .param("id", 1000L)
                    .update();

            Page<Transaction> result = transactionRepository.findAll(
                    TransactionSpecification.withFilter(USER_ID, new TransactionSpecification.TransactionFilter(
                            null, null, null, null, null, null, null, null, null, null)),
                    PageRequest.of(0, 100)
            );

            assertTrue(result.getContent().stream().noneMatch(t -> t.getId().equals(1000L)));
        }

        @Test
        @DisplayName("should safely handle invalid sort direction and property")
        void shouldHandleInvalidSort() {
            TransactionSpecification.TransactionFilter filter = new TransactionSpecification.TransactionFilter(
                    null, null, null, null, null, null, null, null, null, null
            );
            Sort maliciousSort = Sort.by(Sort.Order.desc("date; DROP TABLE transactions; --"));

            Page<Transaction> result = transactionRepository.findAll(
                    TransactionSpecification.withFilter(USER_ID, filter),
                    PageRequest.of(0, 10, maliciousSort)
            );

            assertFalse(result.isEmpty());
        }

        @ParameterizedTest
        @ValueSource(strings = {"asc", "desc"})
        @DisplayName("should sort by merchant name case-insensitively, merchant-less rows last ascending and first descending")
        void shouldSortByMerchantNameWithBlanksAtTheDirectionalEnd(String direction) {
            jdbcClient.sql("insert into merchants (id, user_id, name) values (950, " + USER_ID + ", 'costco')")
                    .update();
            jdbcClient.sql("""
                    insert into transactions (account_id, category_id, merchant_id, amount, date, description, type)
                    values (1, 2, 950, 10.00, '2026-03-05T00:00:00Z', 'merchant sort lowercase', 'EXPENSE'),
                           (1, 2, null, 10.00, '2026-03-06T00:00:00Z', 'merchant sort blank', 'EXPENSE')
                    """).update();
            TransactionSpecification.TransactionFilter filter = new TransactionSpecification.TransactionFilter(
                    null, null, null, null, null, null, null, null, null, null
            );
            boolean ascending = "asc".equals(direction);
            Sort sort = Sort.by(Sort.Direction.fromString(direction), "merchant.name");

            List<String> names = transactionRepository.findAll(
                            TransactionSpecification.withFilter(USER_ID, filter), PageRequest.of(0, 500, sort))
                    .getContent().stream()
                    .map(t -> t.getMerchant() == null ? null : t.getMerchant().getName())
                    .toList();

            int blankCount = (int) names.stream().filter(java.util.Objects::isNull).count();
            assertTrue(blankCount > 0, "merchant-less transactions must exist");
            List<String> blanks = ascending
                    ? names.subList(names.size() - blankCount, names.size())
                    : names.subList(0, blankCount);
            List<String> named = ascending
                    ? names.subList(0, names.size() - blankCount)
                    : names.subList(blankCount, names.size());
            assertTrue(blanks.stream().allMatch(java.util.Objects::isNull),
                    "merchant-less rows must be one run at the " + (ascending ? "end" : "start"));
            List<String> expected = new ArrayList<>(named);
            expected.sort(ascending
                    ? String.CASE_INSENSITIVE_ORDER
                    : String.CASE_INSENSITIVE_ORDER.reversed());
            assertEquals(expected, named);
            assertTrue(named.contains("costco"));
        }

        @Test
        @DisplayName("should find all transactions for a user across all their accounts")
        void shouldFindByUserId() {
            List<Transaction> result = transactionRepository.findByUserId(USER_ID);

            assertFalse(result.isEmpty());
            assertTrue(result.stream().allMatch(t -> t.getAccount().getUserId().equals(USER_ID)));
            assertTrue(result.stream().anyMatch(t -> t.getAccount().getId().equals(3L)));
        }

        @Test
        @DisplayName("should find recent non-transfer transactions since a date")
        void shouldFindRecentNonTransferTransactions() {
            List<Transaction> result = transactionRepository.findRecentNonTransferTransactions(
                    USER_ID, LocalDate.of(2026, 3, 1));

            assertEquals(3, result.size());
            assertTrue(result.stream().noneMatch(t -> t.getType() == TransactionType.TRANSFER
                    || t.getType() == TransactionType.TRANSFER_IN
                    || t.getType() == TransactionType.TRANSFER_OUT));
        }

        @Test
        @DisplayName("should find expenses since a date, excluding income")
        void shouldFindExpensesSince() {
            List<Transaction> result = transactionRepository.findExpensesSince(USER_ID, LocalDate.of(2026, 3, 1));

            assertEquals(2, result.size());
            assertTrue(result.stream().allMatch(t -> t.getType() == TransactionType.EXPENSE));
        }


        @Test
        @DisplayName("should find transactions by a list of ids, scoped to the user")
        void shouldFindAllById() {
            List<Transaction> result = transactionRepository.findAllById(USER_ID, List.of(1000L, 1002L));

            assertEquals(2, result.size());
            assertTrue(result.stream().map(Transaction::getId).toList().containsAll(List.of(1000L, 1002L)));
        }

        @Test
        @DisplayName("should return empty list for findAllById with no ids")
        void shouldReturnEmptyForFindAllByIdWithNoIds() {
            List<Transaction> result = transactionRepository.findAllById(USER_ID, List.of());

            assertTrue(result.isEmpty());
        }

        @Test
        @DisplayName("should find categories that have at least one transaction (subcategories only)")
        void shouldGetCategoriesWithTransactions() {
            List<Category> result = transactionRepository.getCategoriesWithTransactions(USER_ID);

            assertEquals(5, result.size());
            assertTrue(result.stream().allMatch(c -> c.getParentId() != null));
            assertTrue(result.stream().anyMatch(c -> "Rent".equals(c.getName())));
            assertTrue(result.stream().anyMatch(c -> "Groceries".equals(c.getName())));
        }

        @Test
        @DisplayName("should find merchants that have at least one transaction, excluding null-merchant transactions")
        void shouldGetMerchantsWithTransactions() {
            List<Merchant> result = transactionRepository.getMerchantsWithTransactions(USER_ID);

            assertTrue(result.stream().noneMatch(java.util.Objects::isNull));
            assertEquals(3, result.size());
            assertTrue(result.stream().anyMatch(m -> "Whole Foods".equals(m.getName())));
            assertTrue(result.stream().anyMatch(m -> "Shell".equals(m.getName())));
            assertTrue(result.stream().anyMatch(m -> "My Favorite Cafe".equals(m.getName())));
        }
    }

    @Nested
    @DisplayName("Aggregations")
    class AggregationTests {
        @Test
        @DisplayName("should calculate sum for date range and type")
        void shouldCalculateSum() {
            OffsetDateTime start = LocalDate.of(2026, 3, 1).atStartOfDay().atOffset(ZoneOffset.UTC);
            OffsetDateTime end = LocalDate.of(2026, 3, 31).atTime(23, 59, 59).atOffset(ZoneOffset.UTC);

            BigDecimal sum = transactionReportRepository.getSumByDateRange(USER_ID, start, end, TransactionType.INCOME);

            assertEquals(0, new BigDecimal("500.00").compareTo(sum));
        }

        @Test
        @DisplayName("bug regression: an end boundary finer than microsecond precision must not roll "
                + "over into the next day (PF-828) -- Postgres's timestamptz only has microsecond "
                + "resolution and rounds rather than truncates, so a 9-digit-nanosecond boundary meant "
                + "as \"end of Dec 31\" silently becomes midnight Jan 1, pulling a next-year transaction "
                + "into the prior year's sum")
        void shouldNotRoundYearEndBoundaryIntoNextDay() {
            TransactionCreateRequest nextYearMidnight = TransactionCreateRequest.builder()
                    .accountId(1L)
                    .amount(new BigDecimal("26.99"))
                    .transactionDate(OffsetDateTime.parse("2025-01-01T00:00:00Z"))
                    .description("HLU*HULUPLUS")
                    .type(TransactionType.EXPENSE.name())
                    .build();
            transactionRepository.insert(nextYearMidnight);

            OffsetDateTime start = OffsetDateTime.parse("2024-01-01T00:00:00Z");
            OffsetDateTime end = OffsetDateTime.parse("2024-12-31T23:59:59.999999000Z");

            BigDecimal sum = transactionReportRepository.getSumByDateRange(USER_ID, start, end, TransactionType.EXPENSE);

            assertEquals(0, BigDecimal.ZERO.compareTo(sum));
        }

        @Test
        @DisplayName("should find category totals")
        void shouldFindCategoryTotals() {
            OffsetDateTime start = LocalDate.of(2026, 3, 1).atStartOfDay().atOffset(ZoneOffset.UTC);
            OffsetDateTime end = LocalDate.of(2026, 3, 31).atTime(23, 59, 59).atOffset(ZoneOffset.UTC);

            List<CategoryBreakdownDto> result = transactionReportRepository.findCategoryTotals(USER_ID, start, end);

            assertFalse(result.isEmpty());
            assertTrue(result.stream()
                    .filter(b -> b.category() != null)
                    .anyMatch(b -> "Dining Out".equals(b.category().name())));
        }

        @Test
        @DisplayName("should find TRANSFER_IN rows on credit-card accounts only (PF-848)")
        void shouldFindTransferInOnCreditCardAccountsOnly() {
            TransactionCreateRequest onCreditCard = TransactionCreateRequest.builder()
                    .accountId(3L)
                    .amount(new BigDecimal(AMOUNT))
                    .transactionDate(OffsetDateTime.parse("2026-03-05T00:00:00Z"))
                    .description("Mis-typed refund")
                    .type(TransactionType.TRANSFER_IN.name())
                    .build();
            Long creditCardTxnId = (long) transactionRepository.insert(onCreditCard);

            TransactionCreateRequest onChecking = TransactionCreateRequest.builder()
                    .accountId(1L)
                    .amount(new BigDecimal(AMOUNT))
                    .transactionDate(OffsetDateTime.parse("2026-03-05T00:00:00Z"))
                    .description("Should not be found")
                    .type(TransactionType.TRANSFER_IN.name())
                    .build();
            transactionRepository.insert(onChecking);

            List<Transaction> result = transactionRepository.findTransferInOnCreditCardAccounts(USER_ID);

            List<Long> ids = result.stream().map(Transaction::getId).toList();
            assertTrue(ids.contains(creditCardTxnId));
            assertTrue(result.stream().allMatch(t -> t.getAccount().getId().equals(3L)));
        }

        @Test
        @DisplayName("should find monthly sums for cash flow trend")
        void shouldFindMonthlySums() {
            List<Object[]> result = transactionReportRepository.findMonthlySums(USER_ID, LocalDate.of(2025, 9, 1));

            assertFalse(result.isEmpty());
            Object[] first = result.get(0);
            assertEquals(4, first.length);
        }

        @Test
        @DisplayName("should return zero for uncategorized expense totals when everything is categorized")
        void shouldGetZeroUncategorizedExpenseTotalsWhenAllCategorized() {
            BigDecimal result = transactionReportRepository.getUncategorizedExpenseTotals(USER_ID);

            assertEquals(0, BigDecimal.ZERO.compareTo(result));
        }

        @Test
        @DisplayName("should sum uncategorized expenses once one exists")
        void shouldGetUncategorizedExpenseTotals() {
            TransactionCreateRequest uncategorizedExpense = TransactionCreateRequest.builder()
                    .accountId(1L)
                    .amount(new BigDecimal(AMOUNT))
                    .transactionDate(OffsetDateTime.parse("2026-03-05T00:00:00Z"))
                    .description("Uncategorized Purchase")
                    .type(TransactionType.EXPENSE.name())
                    .build();
            transactionRepository.insert(uncategorizedExpense);

            BigDecimal result = transactionReportRepository.getUncategorizedExpenseTotals(USER_ID);

            assertEquals(0, new BigDecimal(AMOUNT).compareTo(result));
        }

        @Test
        @DisplayName("should calculate net flow from a date, income positive and expense negative")
        void shouldGetNetFlowFromDate() {
            BigDecimal result = transactionRepository.getNetFlowFromDate(1L, LocalDate.of(2026, 3, 1));

            assertEquals(0, new BigDecimal("474.50").compareTo(result));
        }

        @Test
        @DisplayName("bug regression: net flow from a date includes 00:00 UTC on that day and excludes the instant before it (PF-895)")
        void shouldIncludeTheFirstInstantOfTheDateAndExcludeTheInstantBefore() {
            insertFlowRow("INCOME", "20.00", "2033-01-31T23:59:59Z");
            insertFlowRow("EXPENSE", "50.00", "2033-02-01T00:00:00Z");

            BigDecimal fromFebruary = transactionRepository.getNetFlowFromDate(1L, LocalDate.of(2033, 2, 1));
            BigDecimal fromLastDayOfJanuary = transactionRepository.getNetFlowFromDate(1L, LocalDate.of(2033, 1, 31));

            assertEquals(0, new BigDecimal("-50.00").compareTo(fromFebruary));
            assertEquals(0, new BigDecimal("-30.00").compareTo(fromLastDayOfJanuary));
        }

        @Test
        @DisplayName("net flow from a date adds a refund (PF-1039)")
        void shouldAddARefundToTheNetFlow() {
            insertFlowRow("REFUND", "50.00", "2034-02-01T00:00:00Z");

            BigDecimal result = transactionRepository.getNetFlowFromDate(1L, LocalDate.of(2034, 2, 1));

            assertEquals(0, new BigDecimal("50.00").compareTo(result));
        }

        private void insertFlowRow(String type, String amount, String instant) {
            jdbcClient.sql("insert into transactions (account_id, amount, date, description, type) "
                            + "values (1, :amount, :date, 'flow boundary test', :type)")
                    .param(PARAM_AMOUNT, new BigDecimal(amount))
                    .param(PARAM_DATE, OffsetDateTime.parse(instant))
                    .param("type", type)
                    .update();
        }

        @Test
        @DisplayName("should return zero net flow from a date with no later transactions")
        void shouldGetZeroNetFlowFromLatestDate() {
            BigDecimal result = transactionRepository.getNetFlowFromDate(1L, LocalDate.of(2026, 12, 31));

            assertEquals(0, BigDecimal.ZERO.compareTo(result));
        }
    }

    @Nested
    @DisplayName("Status & Counts")
    class StatusTests {
        @Test
        @DisplayName("should get count by category")
        void shouldGetCountByCategory() {
            List<CategoryTransactionsDto> result = transactionRepository.getCountByCategory(USER_ID);

            assertFalse(result.isEmpty());
            assertTrue(result.stream()
                    .filter(c -> c.category() != null)
                    .anyMatch(c -> "Groceries".equals(c.category().name())));
        }

        @Test
        @DisplayName("should count transactions for a specific account")
        void shouldCountByAccountId() {
            long count = transactionRepository.countByAccountId(3L);

            assertEquals(1, count);
        }

        @Test
        @DisplayName("should count transactions for a specific category")
        void shouldCountByCategoryId() {
            long count = transactionRepository.countByCategoryId(9L);

            assertEquals(1, count);
        }
    }

    @Nested
    @DisplayName("Write Operations")
    class WriteTests {
        @Test
        @DisplayName("should find by id and userId")
        void shouldFindByIdAndUserId() {
            Transaction t = transactionRepository.findById(1001L, USER_ID).orElseThrow();
            assertEquals(1001L, t.getId());
            assertEquals(USER_ID, t.getAccount().getUserId());
        }

        @Test
        @DisplayName("should throw error for insecure findById")
        void shouldThrowOnInsecureFind() {
            assertThrows(UnsupportedOperationException.class, () -> transactionRepository.findById(1001L));
        }

        @Test
        @DisplayName("should update transaction")
        void shouldUpdate() {
            Transaction t = transactionRepository.findById(1001L, USER_ID).orElseThrow();
            Transaction updated = t.toBuilder().description("UPDATED DESC").build();
            
            int rows = transactionRepository.update(USER_ID, updated);
            
            assertEquals(1, rows);
            Transaction result = transactionRepository.findById(1001L, USER_ID).orElseThrow();
            assertEquals("UPDATED DESC", result.getDescription());
        }

        @Test
        @DisplayName("should update multiple transactions")
        void shouldUpdateAll() {
            Transaction t1 = transactionRepository.findById(1001L, USER_ID).orElseThrow();
            Transaction t2 = transactionRepository.findById(1002L, USER_ID).orElseThrow();
            
            List<Transaction> list = List.of(
                t1.toBuilder().description("BULK 1").build(),
                t2.toBuilder().description("BULK 2").build()
            );
            
            int total = transactionRepository.updateAll(USER_ID, list);
            assertEquals(2, total);
        }

        @Test
        @DisplayName("should delete by id and userId")
        void shouldDeleteByIdAndUserId() {
            int rows = transactionRepository.deleteById(1001L, USER_ID);
            assertEquals(1, rows);
            assertTrue(transactionRepository.findById(1001L, USER_ID).isEmpty());
        }

        @Test
        @DisplayName("should throw error for insecure deleteById")
        void shouldThrowOnInsecureDelete() {
            assertThrows(UnsupportedOperationException.class, () -> transactionRepository.deleteById(1001L));
        }

        @Test
        @DisplayName("should insert multiple transactions dynamically in batches")
        void shouldInsertAll() {
            List<TransactionCreateRequest> requests = new ArrayList<>();
            int totalRecordsToInsert = 1050;
            
            for (int i = 0; i < totalRecordsToInsert; i++) {
                requests.add(TransactionCreateRequest.builder()
                        .accountId(1L)
                        .amount(new BigDecimal("10.50"))
                        .transactionDate(OffsetDateTime.now(ZoneOffset.UTC))
                        .postDate(OffsetDateTime.now(ZoneOffset.UTC))
                        .description("Batch Insert " + i)
                        .type(TransactionType.EXPENSE.name())
                        .build());
            }

            long beforeCount = transactionRepository.count();

            int inserted = transactionRepository.insertAll(requests);

            assertEquals(totalRecordsToInsert, inserted);
            assertEquals(beforeCount + totalRecordsToInsert, transactionRepository.count());
        }

        @Test
        @DisplayName("should handle empty list on insertAll without failing")
        void shouldHandleEmptyInsertAll() {
            List<TransactionCreateRequest> requests = List.of();

            int inserted = transactionRepository.insertAll(requests);

            assertEquals(0, inserted);
        }

        @Test
        @DisplayName("should delete multiple transactions in one call")
        void shouldDeleteAll() {
            List<Transaction> toDelete = transactionRepository.findAllById(USER_ID, List.of(1000L, 1002L));

            transactionRepository.deleteAll(USER_ID, toDelete);

            assertTrue(transactionRepository.findAllById(USER_ID, List.of(1000L, 1002L)).isEmpty());
        }

        @Test
        @DisplayName("should not fail when deleting a list containing a transaction with no ID")
        void shouldSkipNullIdOnDeleteAll() {
            Transaction noId = Transaction.builder().build();

            assertDoesNotThrow(() -> transactionRepository.deleteAll(USER_ID, List.of(noId)));
        }

        @Test
        @DisplayName("bug regression: insert(Transaction) must persist a fully-resolved transaction "
                + "and return its real generated id -- this overload is unrelated to "
                + "insert(TransactionCreateRequest) (different parameter type, not an override), so "
                + "TransactionService.createTransaction's call was previously binding to "
                + "JdbcRepository's throwing default and failing every single-transaction create")
        void shouldInsertResolvedTransaction() {
            Transaction transaction = Transaction.builder()
                    .account(com.mayureshpatel.pfdataservice.domain.account.Account.builder().id(1L).build())
                    .category(Category.builder().id(9L).build())
                    .amount(new BigDecimal("15.00"))
                    .transactionDate(OffsetDateTime.parse("2026-03-10T00:00:00Z"))
                    .description("New Resolved Transaction")
                    .type(TransactionType.EXPENSE)
                    .merchant(Merchant.builder().id(1L).build())
                    .build();

            int newId = transactionRepository.insert(transaction);

            Transaction persisted = transactionRepository.findById((long) newId, USER_ID).orElseThrow();
            assertEquals("New Resolved Transaction", persisted.getDescription());
            assertEquals(0, new BigDecimal("15.00").compareTo(persisted.getAmount()));
        }

        @Test
        @DisplayName("insert(Transaction) must not throw when category or merchant is unset")
        void shouldInsertResolvedTransactionWithoutCategoryOrMerchant() {
            Transaction transaction = Transaction.builder()
                    .account(com.mayureshpatel.pfdataservice.domain.account.Account.builder().id(1L).build())
                    .amount(new BigDecimal("20.00"))
                    .transactionDate(OffsetDateTime.parse("2026-03-10T00:00:00Z"))
                    .description("No Category Or Merchant")
                    .type(TransactionType.INCOME)
                    .build();

            assertDoesNotThrow(() -> transactionRepository.insert(transaction));
        }
    }

    @Nested
    @DisplayName("findAllDescriptions")
    class FindAllDescriptionsTests {

        private void insertTransaction(long accountId, String description, int times) {
            for (int i = 0; i < times; i++) {
                jdbcClient.sql("""
                        insert into transactions (account_id, amount, date, description, type)
                        values (:accountId, 10.00, '2030-01-01T00:00:00Z', :description, 'EXPENSE')
                        """)
                        .param(PARAM_ACCOUNT_ID, accountId)
                        .param(PARAM_DESCRIPTION, description)
                        .update();
            }
        }

        @Test
        @DisplayName("should return every description most used first, folded and linked like findDescriptions")
        void shouldReturnAllInUsageOrder() {
            insertTransaction(1L, "ZZG KROGER #431", 3);
            insertTransaction(1L, "zzg kroger  #431", 1);
            insertTransaction(1L, "ZZG KROGER FUEL #1696", 2);
            jdbcClient.sql("""
                    insert into merchant_description_links (user_id, merchant_id, description, normalized_description)
                    values (:userId, 2, 'ZZG KROGER FUEL #1696', 'zzg kroger fuel #1696')
                    """).param(PARAM_USER_ID, USER_ID).update();

            List<TransactionDescriptionDto> all = transactionDescriptionRepository.findAllDescriptions(USER_ID, false).stream()
                    .filter(d -> d.description().toLowerCase(Locale.ROOT).startsWith("zzg")).toList();
            List<TransactionDescriptionDto> unlinked = transactionDescriptionRepository.findAllDescriptions(USER_ID, true).stream()
                    .filter(d -> d.description().toLowerCase(Locale.ROOT).startsWith("zzg")).toList();

            assertEquals(2, all.size());
            assertEquals("ZZG KROGER #431", all.get(0).description());
            assertEquals(4L, all.get(0).transactionCount());
            assertEquals(2L, all.get(1).merchantId());
            assertEquals(1, unlinked.size());
            assertEquals("ZZG KROGER #431", unlinked.get(0).description());
        }

        @Test
        @DisplayName("should not return another user's descriptions")
        void shouldScopeToUser() {
            insertTransaction(1L, "ZZG Only Mine #1", 1);

            List<TransactionDescriptionDto> other = transactionDescriptionRepository.findAllDescriptions(2L, false);

            assertTrue(other.stream().noneMatch(d -> d.description().startsWith("ZZG")));
        }
    }

    @Nested
    @DisplayName("findDescriptionAmounts")
    class FindDescriptionAmountsTests {

        private void insertTransaction(long accountId, String description, String amount, boolean deleted) {
            jdbcClient.sql("""
                    insert into transactions (account_id, amount, date, description, type, deleted_at)
                    values (:accountId, cast(:amount as numeric), '2030-01-01T00:00:00Z', :description, 'EXPENSE',
                            case when :deleted then now() end)
                    """)
                    .param(PARAM_ACCOUNT_ID, accountId)
                    .param(PARAM_DESCRIPTION, description)
                    .param(PARAM_AMOUNT, amount)
                    .param("deleted", deleted)
                    .update();
        }

        @Test
        @DisplayName("should return each live transaction's raw description and amount, skipping deleted ones")
        void shouldReturnLiveRows() {
            insertTransaction(1L, "ZZA KROGER #1", "12.50", false);
            insertTransaction(1L, "ZZA KROGER #1", "3.00", false);
            insertTransaction(1L, "ZZA DELETED", "9.00", true);

            List<DescriptionAmountDto> rows = transactionDescriptionRepository.findDescriptionAmounts(USER_ID).stream()
                    .filter(r -> r.description().startsWith("ZZA")).toList();

            assertEquals(2, rows.size());
            assertTrue(rows.stream().allMatch(r -> "ZZA KROGER #1".equals(r.description())));
            assertTrue(rows.stream().anyMatch(r -> r.amount().compareTo(new BigDecimal("12.50")) == 0));
        }

        @Test
        @DisplayName("should not return another user's transactions")
        void shouldScopeToUser() {
            insertTransaction(1L, "ZZA Only Mine", "1.00", false);

            List<DescriptionAmountDto> other = transactionDescriptionRepository.findDescriptionAmounts(2L);

            assertTrue(other.stream().noneMatch(r -> r.description().startsWith("ZZA")));
        }
    }

    @Nested
    @DisplayName("findDescriptions")
    class FindDescriptionsTests {

        private static final String SEARCH = "zzq";
        private static final String COSTCO = "ZZQ Costco";
        private static final String UNLINKED = "ZZQ Unlinked";
        private static final String LINKED = "ZZQ Linked";
        private static final String LINKED_KEY = "zzq linked";
        private static final Long USER_2 = 2L;
        private static final Long MERCHANT_AMAZON = 2L;

        private void insertTransaction(long accountId, String description) {
            jdbcClient.sql("""
                    insert into transactions (account_id, amount, date, description, type)
                    values (:accountId, 10.00, '2030-01-01T00:00:00Z', :description, 'EXPENSE')
                    """)
                    .param(PARAM_ACCOUNT_ID, accountId)
                    .param(PARAM_DESCRIPTION, description)
                    .update();
        }

        private void insertLink(long userId, long merchantId, String description, String normalized) {
            jdbcClient.sql("""
                    insert into merchant_description_links (user_id, merchant_id, description, normalized_description)
                    values (:userId, :merchantId, :description, :normalized)
                    """)
                    .param(PARAM_USER_ID, userId)
                    .param("merchantId", merchantId)
                    .param(PARAM_DESCRIPTION, description)
                    .param("normalized", normalized)
                    .update();
        }

        @Test
        @DisplayName("should group descriptions that differ only in case or spacing and sum their counts")
        void shouldGroupByNormalizedDescription() {
            insertTransaction(1L, "ZZQ Chick-fil-A #1");
            insertTransaction(1L, "ZZQ Chick-fil-A #1");
            insertTransaction(2L, "ZZQ CHICK-FIL-A  #1");

            Page<TransactionDescriptionDto> result = transactionDescriptionRepository.findDescriptions(
                    USER_ID, SEARCH, false, PageRequest.of(0, 10));

            assertEquals(1, result.getTotalElements());
            assertEquals(3L, result.getContent().get(0).transactionCount());
            assertEquals("ZZQ Chick-fil-A #1", result.getContent().get(0).description());
        }

        @Test
        @DisplayName("should fold leading and trailing tabs and line breaks the same way the link key does")
        void shouldFoldSurroundingWhitespaceLikeTheLinkKey() {
            insertTransaction(1L, "ZZQ Trail\r");
            insertTransaction(1L, "ZZQ Trail");
            insertLink(USER_ID, MERCHANT_AMAZON, "ZZQ Trail", "zzq trail");

            List<TransactionDescriptionDto> result = transactionDescriptionRepository.findDescriptions(
                    USER_ID, "zzq trail", false, PageRequest.of(0, 10)).getContent();

            assertEquals(1, result.size());
            assertEquals(2L, result.get(0).transactionCount());
            assertEquals(MERCHANT_AMAZON, result.get(0).merchantId());
        }

        @Test
        @DisplayName("should not count soft-deleted transactions")
        void shouldIgnoreSoftDeleted() {
            insertTransaction(1L, "ZZQ Gone");
            jdbcClient.sql("update transactions set deleted_at = now() where description = 'ZZQ Gone'").update();

            Page<TransactionDescriptionDto> result = transactionDescriptionRepository.findDescriptions(
                    USER_ID, SEARCH, false, PageRequest.of(0, 10));

            assertEquals(0, result.getTotalElements());
        }

        @Test
        @DisplayName("should not include another user's transactions or links")
        void shouldBeOwnerScoped() {
            insertTransaction(1L, COSTCO);
            insertTransaction(4L, COSTCO);
            insertTransaction(4L, COSTCO);
            jdbcClient.sql("insert into merchants (id, user_id, name) values (900, :userId, 'Other Costco')")
                    .param(PARAM_USER_ID, USER_2)
                    .update();
            insertLink(USER_2, 900L, COSTCO, "zzq costco");

            Page<TransactionDescriptionDto> result = transactionDescriptionRepository.findDescriptions(
                    USER_ID, SEARCH, false, PageRequest.of(0, 10));

            assertEquals(1, result.getTotalElements());
            assertEquals(1L, result.getContent().get(0).transactionCount());
            assertNull(result.getContent().get(0).merchantId());
        }

        @Test
        @DisplayName("should return the linked merchant id and name, or null when unlinked")
        void shouldReturnLinkedMerchant() {
            insertTransaction(1L, LINKED);
            insertTransaction(1L, UNLINKED);
            insertLink(USER_ID, MERCHANT_AMAZON, LINKED_KEY, LINKED_KEY);

            List<TransactionDescriptionDto> result = transactionDescriptionRepository.findDescriptions(
                    USER_ID, SEARCH, false, PageRequest.of(0, 10)).getContent();

            TransactionDescriptionDto linked = result.stream().filter(d -> LINKED.equals(d.description())).findFirst().orElseThrow();
            TransactionDescriptionDto unlinked = result.stream().filter(d -> UNLINKED.equals(d.description())).findFirst().orElseThrow();
            assertEquals(MERCHANT_AMAZON, linked.merchantId());
            assertEquals("Amazon", linked.merchantName());
            assertNull(unlinked.merchantId());
            assertNull(unlinked.merchantName());
        }

        @Test
        @DisplayName("should filter by case-insensitive search and treat LIKE wildcards literally")
        void shouldSearchAndEscapeWildcards() {
            insertTransaction(1L, "ZZQ Fifty% Off");
            insertTransaction(1L, "ZZQ Fiftyx Off");

            Page<TransactionDescriptionDto> literal = transactionDescriptionRepository.findDescriptions(
                    USER_ID, "FIFTY%", false, PageRequest.of(0, 10));
            Page<TransactionDescriptionDto> wildcard = transactionDescriptionRepository.findDescriptions(
                    USER_ID, "%", false, PageRequest.of(0, 10));

            assertEquals(1, literal.getTotalElements());
            assertEquals("ZZQ Fifty% Off", literal.getContent().get(0).description());
            assertEquals(List.of("ZZQ Fifty% Off"), wildcard.getContent().stream()
                    .map(TransactionDescriptionDto::description).filter(d -> d.startsWith("ZZQ")).toList());
        }

        @Test
        @DisplayName("should return only unlinked rows when unlinkedOnly, with totals reflecting the filter")
        void shouldFilterUnlinkedOnly() {
            insertTransaction(1L, LINKED);
            insertTransaction(1L, UNLINKED);
            insertLink(USER_ID, MERCHANT_AMAZON, LINKED_KEY, LINKED_KEY);

            Page<TransactionDescriptionDto> result = transactionDescriptionRepository.findDescriptions(
                    USER_ID, SEARCH, true, PageRequest.of(0, 10));

            assertEquals(1, result.getTotalElements());
            assertEquals(UNLINKED, result.getContent().get(0).description());
        }

        @Test
        @DisplayName("should order by transaction count descending then description, and page")
        void shouldOrderAndPage() {
            insertTransaction(1L, "ZZQ B");
            insertTransaction(1L, "ZZQ A");
            insertTransaction(1L, "ZZQ C");
            insertTransaction(1L, "ZZQ C");

            Page<TransactionDescriptionDto> first = transactionDescriptionRepository.findDescriptions(
                    USER_ID, SEARCH, false, PageRequest.of(0, 2));
            Page<TransactionDescriptionDto> second = transactionDescriptionRepository.findDescriptions(
                    USER_ID, SEARCH, false, PageRequest.of(1, 2));

            assertEquals(3, first.getTotalElements());
            assertEquals(List.of("ZZQ C", "ZZQ A"), first.getContent().stream().map(TransactionDescriptionDto::description).toList());
            assertEquals(List.of("ZZQ B"), second.getContent().stream().map(TransactionDescriptionDto::description).toList());
        }
    }

    @Nested
    @DisplayName("Candidate Prefilter (PF-900)")
    class CandidateTests {

        private long insertTransaction(long accountId, String description) {
            return jdbcClient.sql("""
                    insert into transactions (account_id, category_id, merchant_id, amount, date, description, type)
                    values (:accountId, 2, 1, 10.00, '2030-01-01T00:00:00Z', :description, 'EXPENSE')
                    returning id
                    """)
                    .param(PARAM_ACCOUNT_ID, accountId)
                    .param(PARAM_DESCRIPTION, description)
                    .query(Long.class)
                    .single();
        }

        private List<String> descriptions(List<Transaction> transactions) {
            return transactions.stream().map(Transaction::getDescription).sorted().toList();
        }

        @Test
        @DisplayName("findCandidates_matchesKeywordCaseInsensitively")
        void findCandidates_matchesKeywordCaseInsensitively() {
            insertTransaction(1L, "ZZQ Starbucks #12");
            insertTransaction(1L, "ZZQ Other");

            List<Transaction> result = transactionRepository.findCandidatesByDescriptionKeywords(
                    USER_ID, List.of("STARBUCKS"));

            assertEquals(List.of("ZZQ Starbucks #12"), descriptions(result));
        }

        @Test
        @DisplayName("findCandidates_multipleKeywordsAreOr")
        void findCandidates_multipleKeywordsAreOr() {
            insertTransaction(1L, "ZZQ Alpha");
            insertTransaction(1L, "ZZQ Beta");
            insertTransaction(1L, "ZZQ Gamma");

            List<Transaction> result = transactionRepository.findCandidatesByDescriptionKeywords(
                    USER_ID, List.of("alpha", "  ", "gamma"));

            assertEquals(List.of("ZZQ Alpha", "ZZQ Gamma"), descriptions(result));
        }

        @Test
        @DisplayName("findCandidates_keywordsPastTheChunkSizeStillMatchAndOverlapsAreReturnedOnce")
        void findCandidates_keywordsPastTheChunkSizeStillMatch() {
            insertTransaction(1L, "ZZQ first zzqkey00");
            insertTransaction(1L, "ZZQ last zzqkey44");
            insertTransaction(1L, "ZZQ both zzqkey01 zzqkey30");
            List<String> keywords = IntStream.range(0, 45).mapToObj(i -> String.format("zzqkey%02d", i)).toList();

            List<Transaction> result = transactionRepository.findCandidatesByDescriptionKeywords(USER_ID, keywords);

            assertEquals(List.of("ZZQ both zzqkey01 zzqkey30", "ZZQ first zzqkey00", "ZZQ last zzqkey44"),
                    descriptions(result));
        }

        @Test
        @DisplayName("findCandidates_percentAndUnderscoreAreLiteral")
        void findCandidates_percentAndUnderscoreAreLiteral() {
            insertTransaction(1L, "ZZQ 500 coffee");
            insertTransaction(1L, "ZZQ 50% off");
            insertTransaction(1L, "ZZQ abc");
            insertTransaction(1L, "ZZQ a_c");

            List<Transaction> percent = transactionRepository.findCandidatesByDescriptionKeywords(
                    USER_ID, List.of("50%"));
            List<Transaction> underscore = transactionRepository.findCandidatesByDescriptionKeywords(
                    USER_ID, List.of("a_c"));

            assertEquals(List.of("ZZQ 50% off"), descriptions(percent));
            assertEquals(List.of("ZZQ a_c"), descriptions(underscore));
        }

        @Test
        @DisplayName("findCandidates_backslashIsLiteral")
        void findCandidates_backslashIsLiteral() {
            insertTransaction(1L, "ZZQ a\\b path");
            insertTransaction(1L, "ZZQ ab path");

            List<Transaction> result = transactionRepository.findCandidatesByDescriptionKeywords(
                    USER_ID, List.of("a\\b"));

            assertEquals(List.of("ZZQ a\\b path"), descriptions(result));
        }

        @Test
        @DisplayName("findCandidates_otherUsersTransactionsNeverReturned")
        void findCandidates_otherUsersTransactionsNeverReturned() {
            insertTransaction(1L, "ZZQ Mine");
            insertTransaction(4L, "ZZQ Theirs");

            List<Transaction> result = transactionRepository.findCandidatesByDescriptionKeywords(
                    USER_ID, List.of("zzq"));

            assertEquals(List.of("ZZQ Mine"), descriptions(result));
        }

        @Test
        @DisplayName("findCandidates_deletedTransactionsExcluded")
        void findCandidates_deletedTransactionsExcluded() {
            insertTransaction(1L, "ZZQ Kept");
            long goneId = insertTransaction(1L, "ZZQ Gone");
            jdbcClient.sql(SOFT_DELETE_SQL)
                    .param("id", goneId).update();

            List<Transaction> result = transactionRepository.findCandidatesByDescriptionKeywords(
                    USER_ID, List.of("zzq"));

            assertEquals(List.of("ZZQ Kept"), descriptions(result));
        }

        @Test
        @DisplayName("findCandidates_emptyOrBlankKeywords_returnsEmptyWithoutQuery")
        void findCandidates_emptyOrBlankKeywords_returnsEmptyWithoutQuery() {
            JdbcClient mockClient = mock(JdbcClient.class);
            TransactionRepository repo = new TransactionRepository(mockClient, null, null, null, null);

            List<Transaction> nullResult = repo.findCandidatesByDescriptionKeywords(USER_ID, null);
            List<Transaction> emptyResult = repo.findCandidatesByDescriptionKeywords(USER_ID, List.of());
            List<Transaction> blankResult = repo.findCandidatesByDescriptionKeywords(USER_ID, List.of("", "   "));

            assertTrue(nullResult.isEmpty());
            assertTrue(emptyResult.isEmpty());
            assertTrue(blankResult.isEmpty());
            verifyNoInteractions(mockClient);
        }

        @Test
        @DisplayName("findCandidates_hydratesAccountCategoryAndMerchant")
        void findCandidates_hydratesAccountCategoryAndMerchant() {
            insertTransaction(1L, "ZZQ Hydrated");

            List<Transaction> result = transactionRepository.findCandidatesByDescriptionKeywords(
                    USER_ID, List.of("hydrated"));

            assertEquals(1, result.size());
            Transaction t = result.get(0);
            assertEquals("Main Checking", t.getAccount().getName());
            assertEquals("Food", t.getCategory().getName());
            assertEquals("Whole Foods", t.getMerchant().getName());
        }
    }

    @Nested
    @DisplayName("Merchant Rule Apply (PF-907)")
    class MerchantApplyTests {

        private long insert(long accountId, Long merchantId, String description) {
            return jdbcClient.sql("""
                    insert into transactions (account_id, category_id, merchant_id, amount, date, description, type)
                    values (:accountId, 2, :merchantId, 10.00, '2030-01-01T00:00:00Z', :description, 'EXPENSE')
                    returning id
                    """)
                    .param(PARAM_ACCOUNT_ID, accountId)
                    .param("merchantId", merchantId)
                    .param(PARAM_DESCRIPTION, description)
                    .query(Long.class)
                    .single();
        }

        private Long merchantOf(long transactionId) {
            return jdbcClient.sql("select merchant_id from transactions where id = :id")
                    .param("id", transactionId).query(Long.class).optional().orElse(null);
        }

        private List<String> zzm(List<Transaction> transactions) {
            return transactions.stream().map(Transaction::getDescription)
                    .filter(d -> d.startsWith("ZZM")).sorted().toList();
        }

        @Test
        @DisplayName("findMerchantless_excludesMerchantDeletedAndOtherUsersRows")
        void findMerchantless_excludesMerchantDeletedAndOtherUsersRows() {
            insert(1L, null, "ZZM Mine");
            insert(1L, 1L, "ZZM Has Merchant");
            long gone = insert(1L, null, "ZZM Gone");
            jdbcClient.sql(SOFT_DELETE_SQL).param("id", gone).update();
            insert(4L, null, "ZZM Theirs");

            List<Transaction> result = transactionRepository.findMerchantlessByUserId(USER_ID);

            assertEquals(List.of("ZZM Mine"), zzm(result));
        }

        @Test
        @DisplayName("assignMerchants_changesOnlyMerchantlessRowsOfTheUserAndCountsThem")
        void assignMerchants_changesOnlyMerchantlessRowsOfTheUserAndCountsThem() {
            long open = insert(1L, null, "ZZM Open");
            long taken = insert(1L, 2L, "ZZM Taken");
            long theirs = insert(4L, null, "ZZM Theirs");
            long gone = insert(1L, null, "ZZM Gone");
            jdbcClient.sql(SOFT_DELETE_SQL).param("id", gone).update();

            int changed = transactionRepository.assignMerchantsWhereMissing(USER_ID,
                    Map.of(open, 3L, taken, 3L, theirs, 3L, gone, 3L));

            assertEquals(1, changed);
            assertEquals(3L, merchantOf(open));
            assertEquals(2L, merchantOf(taken));
            assertNull(merchantOf(theirs));
            assertNull(merchantOf(gone));
        }

        @Test
        @DisplayName("assignMerchants_rowThatGainedMerchantSincePreview_isNotOverwrittenAndSecondRunChangesNothing")
        void assignMerchants_rowThatGainedMerchantSincePreview_isNotOverwrittenAndSecondRunChangesNothing() {
            long raced = insert(1L, null, "ZZM Raced");
            long plain = insert(1L, null, "ZZM Plain");
            jdbcClient.sql("update transactions set merchant_id = 4 where id = :id").param("id", raced).update();

            int first = transactionRepository.assignMerchantsWhereMissing(USER_ID, Map.of(raced, 3L, plain, 3L));
            int second = transactionRepository.assignMerchantsWhereMissing(USER_ID, Map.of(raced, 3L, plain, 3L));

            assertEquals(1, first);
            assertEquals(0, second);
            assertEquals(4L, merchantOf(raced));
            assertEquals(3L, merchantOf(plain));
        }

        @Test
        @DisplayName("fillByDescriptions_fillsOnlyMerchantlessLiveRowsOfTheUserWithAMatchingFoldedDescription")
        void fillByDescriptions_fillsOnlyMatchingMerchantlessRows() {
            long open = insert(1L, null, "  ZZM   Fill #1 ");
            long nbsp = insert(1L, null, "ZZM\u00A0FILL #1");
            long other = insert(1L, null, "ZZM Fill #2");
            long taken = insert(1L, 2L, "ZZM Fill #1");
            long theirs = insert(4L, null, "ZZM Fill #1");
            long gone = insert(1L, null, "ZZM Fill #1");
            jdbcClient.sql(SOFT_DELETE_SQL).param("id", gone).update();

            List<Long> filled = transactionDescriptionRepository.fillMerchantByNormalizedDescriptions(USER_ID, 3L, List.of("zzm fill #1"));

            assertEquals(List.of(open, nbsp), filled.stream().sorted().toList());
            assertEquals(3L, merchantOf(open));
            assertEquals(3L, merchantOf(nbsp));
            assertNull(merchantOf(other));
            assertEquals(2L, merchantOf(taken));
            assertNull(merchantOf(theirs));
            assertNull(merchantOf(gone));
            assertTrue(transactionDescriptionRepository.fillMerchantByNormalizedDescriptions(USER_ID, 3L, List.of()).isEmpty());
        }

        @Test
        @DisplayName("clearIfCurrent_clearsOnlyRowsOfTheUserStillCarryingTheMerchant")
        void clearIfCurrent_clearsOnlyRowsStillCarryingTheMerchant() {
            long kept = insert(1L, 3L, "ZZM Clear A");
            long changed = insert(1L, 2L, "ZZM Clear B");
            long theirs = insert(4L, 3L, "ZZM Clear C");

            List<Long> cleared = transactionDescriptionRepository.clearMerchantIfCurrent(USER_ID, 3L, List.of(kept, changed, theirs));

            assertEquals(List.of(kept), cleared);
            assertNull(merchantOf(kept));
            assertEquals(2L, merchantOf(changed));
            assertEquals(3L, merchantOf(theirs));
            assertTrue(transactionDescriptionRepository.clearMerchantIfCurrent(USER_ID, 3L, List.of()).isEmpty());
        }

        @Test
        @DisplayName("assignMerchants_emptyInput_returnsZero")
        void assignMerchants_emptyInput_returnsZero() {
            assertEquals(0, transactionRepository.assignMerchantsWhereMissing(USER_ID, Map.of()));
            assertEquals(0, transactionRepository.assignMerchantsWhereMissing(USER_ID, null));
        }
    }

    @Nested
    @DisplayName("getNetFlowFromDate with manual-balance types")
    class NetFlowManualTypesTests {

        private void insertTx(long accountId, String type, String amount) {
            jdbcClient.sql("""
                            insert into transactions (account_id, amount, date, description, type)
                            values (:accountId, :amount, :date, 'net flow test', :type)
                            """)
                    .param(PARAM_ACCOUNT_ID, accountId)
                    .param(PARAM_AMOUNT, new BigDecimal(amount))
                    .param(PARAM_DATE, OffsetDateTime.parse("2041-05-10T12:00:00Z"))
                    .param("type", type)
                    .update();
        }

        @Test
        @DisplayName("contribution, employer contribution and earnings add their absolute amount on a DERIVED account")
        void shouldAddNewTypesAsInflow() {
            insertTx(2L, "CONTRIBUTION", "10.00");
            insertTx(2L, "EMPLOYER_CONTRIBUTION", "20.00");
            insertTx(2L, "EARNINGS", "30.00");

            BigDecimal result = transactionRepository.getNetFlowFromDate(2L, LocalDate.of(2041, 5, 1));

            assertEquals(0, new BigDecimal("60.00").compareTo(result));
        }

        @Test
        @DisplayName("a MANUAL account's transactions are excluded; a DERIVED account's are not")
        void shouldExcludeManualAccounts() {
            jdbcClient.sql("update accounts set balance_mode = 'MANUAL' where id = 2").update();
            insertTx(2L, "CONTRIBUTION", "500.00");
            insertTx(1L, "CONTRIBUTION", "70.00");

            BigDecimal manual = transactionRepository.getNetFlowFromDate(2L, LocalDate.of(2041, 5, 1));
            BigDecimal derived = transactionRepository.getNetFlowFromDate(1L, LocalDate.of(2041, 5, 1));

            assertEquals(0, BigDecimal.ZERO.compareTo(manual));
            assertEquals(0, new BigDecimal("70.00").compareTo(derived));
        }
    }
}
