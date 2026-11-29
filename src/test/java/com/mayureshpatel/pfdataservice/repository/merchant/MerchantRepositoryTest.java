package com.mayureshpatel.pfdataservice.repository.merchant;

import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.domain.merchant.MerchantListFilter;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantBreakdownDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantCreateRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantUpdateRequest;
import com.mayureshpatel.pfdataservice.repository.BaseRepositoryTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

/** Verifies {@code MerchantRepository} against a real PostgreSQL instance (via {@link BaseRepositoryTest}'s Testcontainers setup and a shared baseline fixture), exercising the JDBC Client mapping, pagination, search, and ownership-scoped writes directly rather than mocking them. */
@Import(MerchantRepository.class)
@DisplayName("MerchantRepository Integration Tests (PostgreSQL)")
class MerchantRepositoryTest extends BaseRepositoryTest {

    @Autowired
    private MerchantRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    private static final Long USER_1 = 1L;
    private static final Long USER_2 = 2L;
    private static final Long MERCHANT_WHOLE_FOODS = 1L;
    private static final Long MERCHANT_AMAZON = 2L;
    private static final Long MERCHANT_CAFE = 4L; // MERCHANT_NAME_CAFE, baseline's own merchant
    private static final String MERCHANT_NAME_CAFE = "My Favorite Cafe";
    private static final String CAFE_SEARCH = "favorite";
    private static final String FILTER_PREFIX = "pff";
    private static final String FILTER_KROGER = "PFF Kroger";
    private static final String CITY_ATLANTA = "Atlanta";
    private static final String PAGE_KROGER = "PFP Kroger";
    private static final String PAGE_KROGER_FUEL = "PFP Kroger Fuel";
    private static final String TIED_NAME = "PFT Same Name";
    private static final String TIED_SEARCH = "pft";

    /**
     * {@code findById}/{@code findAllByUserId} read correctly against the baseline fixture; the
     * paginated {@code findAllByUserId(userId, search, pageable)} overload (PF-320) honors the
     * requested page size with a correct total count, and its PF-845 search term matches
     * case-insensitively against either {@code name} or {@code city}, returning an empty page
     * (not an error) for no matches. {@code findByIdAndUserId} (PF-220) returns empty -- not the
     * merchant -- for the right id under the wrong user.
     */
    @Nested
    @DisplayName("Find Operations")
    class FindTests {
        @Test
        @DisplayName("should find a merchant by ID")
        void shouldFindById() {
            // act
            Optional<Merchant> result = repository.findById(MERCHANT_WHOLE_FOODS);

            // assert & verify
            assertTrue(result.isPresent());
            assertEquals("Whole Foods", result.get().getName());
            assertEquals(USER_1, result.get().getUserId());
        }

        @Test
        @DisplayName("PF-981: should load the user's merchants by id in one call, skipping another user's ids")
        void shouldFindByIdsAndUserId() {
            // arrange
            Long otherUsersMerchant = jdbcClient.sql("select id from merchants where user_id = :userId limit 1")
                    .param("userId", USER_2).query(Long.class).optional().orElse(-1L);

            // act
            List<Merchant> result = repository.findByIdsAndUserId(List.of(MERCHANT_WHOLE_FOODS, MERCHANT_AMAZON, otherUsersMerchant), USER_1);
            List<Merchant> none = repository.findByIdsAndUserId(List.of(), USER_1);

            // assert & verify
            assertEquals(2, result.size());
            assertTrue(result.stream().allMatch(m -> USER_1.equals(m.getUserId())));
            assertTrue(none.isEmpty());
        }

        @Test
        @DisplayName("should find all merchants for a user")
        void shouldFindAllByUserId() {
            // act -- baseline seeds 4 merchants for USER_1 (Whole Foods, Amazon, Shell, My Favorite Cafe)
            List<Merchant> result = repository.findAllByUserId(USER_1);

            // assert & verify
            assertEquals(4, result.size());
            assertTrue(result.stream().anyMatch(m -> MERCHANT_NAME_CAFE.equals(m.getName())));
        }

        @Test
        @DisplayName("PF-320: should return a Page honoring the requested page size and total count")
        void shouldFindAllByUserIdPaged() {
            // arrange
            Pageable pageable = PageRequest.of(0, 1);

            // act
            Page<Merchant> result = repository.findAllByUserId(USER_1, null, pageable);

            // assert & verify
            assertEquals(1, result.getContent().size());
            assertEquals(4, result.getTotalElements());
            assertEquals(4, result.getTotalPages());
        }

        @Test
        @DisplayName("PF-845: should filter by a case-insensitive search term matched against name or city")
        void shouldFindAllByUserIdWithSearchByName() {
            // arrange
            Pageable pageable = PageRequest.of(0, 20);

            // act
            Page<Merchant> matches = repository.findAllByUserId(USER_1, CAFE_SEARCH, pageable);
            Page<Merchant> noMatches = repository.findAllByUserId(USER_1, "nonexistent-merchant-xyz", pageable);

            // assert & verify
            assertEquals(1, matches.getTotalElements());
            assertEquals(MERCHANT_NAME_CAFE, matches.getContent().get(0).getName());
            assertTrue(noMatches.getContent().isEmpty());
            assertEquals(0, noMatches.getTotalElements());
        }

        @Test
        @DisplayName("should include each merchant's own description link count, never another user's")
        void shouldIncludeLinkCount() {
            // arrange
            jdbcClient.sql("""
                    insert into merchant_description_links (user_id, merchant_id, description, normalized_description)
                    values (1, 4, 'CAFE ONE', 'cafe one'), (1, 4, 'CAFE TWO', 'cafe two'), (1, 1, 'WF', 'wf')
                    """).update();

            // act
            List<Merchant> result = repository.findAllByUserId(USER_1, null, PageRequest.of(0, 20)).getContent();
            List<Merchant> searched = repository.findAllByUserId(USER_1, CAFE_SEARCH, PageRequest.of(0, 20)).getContent();

            // assert & verify
            assertEquals(2, result.stream().filter(m -> m.getId() == 4L).findFirst().orElseThrow().getLinkCount());
            assertEquals(1, result.stream().filter(m -> m.getId() == 1L).findFirst().orElseThrow().getLinkCount());
            assertEquals(0, result.stream().filter(m -> m.getId() == 2L).findFirst().orElseThrow().getLinkCount());
            assertEquals(2, searched.get(0).getLinkCount());
        }

        @Test
        @DisplayName("PF-986: should count each merchant's own rules and live transactions, skipping deleted ones")
        void shouldIncludeRuleAndTransactionCounts() {
            // arrange
            int baselineTransactions = repository.findAllByUserId(USER_1, CAFE_SEARCH, PageRequest.of(0, 20))
                    .getContent().get(0).getTransactionCount();
            jdbcClient.sql("insert into merchant_rules (user_id, merchant_id) values (1, 4), (1, 4), (1, 1)").update();
            jdbcClient.sql("""
                    insert into transactions (account_id, merchant_id, amount, date, description, type, deleted_at)
                    values (1, 4, 5.00, '2026-03-05T00:00:00Z', 'cafe a', 'EXPENSE', null),
                           (1, 4, 6.00, '2026-03-06T00:00:00Z', 'cafe b', 'EXPENSE', null),
                           (1, 4, 7.00, '2026-03-07T00:00:00Z', 'cafe gone', 'EXPENSE', now())
                    """).update();

            // act
            Merchant cafe = repository.findAllByUserId(USER_1, CAFE_SEARCH, PageRequest.of(0, 20)).getContent().get(0);

            // assert & verify
            assertEquals(2, cafe.getRuleCount());
            assertEquals(baselineTransactions + 2, cafe.getTransactionCount());
        }

        @Test
        @DisplayName("PF-986: should mark names that share a whole-word prefix, in either direction, but not a partial word")
        void shouldFindSimilarNames() {
            // arrange
            for (String name : List.of("PFS Kroger", "pfs kroger Fuel Center", "PFS Krogerville", "PFS Kroger Pharmacy")) {
                repository.insert(MerchantCreateRequest.builder().userId(USER_1).name(name).build());
            }
            repository.insert(MerchantCreateRequest.builder().userId(USER_2).name("PFS Kroger Deli").build());

            // act
            List<Merchant> rows = repository.findAllByUserId(USER_1, "pfs", PageRequest.of(0, 20)).getContent();

            // assert & verify
            assertEquals(List.of("pfs kroger Fuel Center", "PFS Kroger Pharmacy"), similarOf(rows, "PFS Kroger"));
            assertEquals(List.of("PFS Kroger"), similarOf(rows, "pfs kroger Fuel Center"));
            assertEquals(List.of(), similarOf(rows, "PFS Krogerville"));
        }

        @Test
        @DisplayName("PF-998: should match exact names past case and outer spaces, prefixes at any word, and nothing past punctuation")
        void shouldFindSimilarNamesAtEveryWordBoundary() {
            // arrange
            for (String name : List.of("PFW Shell", " pfw shell ", "PFW Shell!", "PFW Shell Oil Co", "pfw shell oil",
                    "PFW Café", "pfw café Bleu", "PFW Caféteria", "PFW Kroger", "PFW Kroger  Fuel", "PFW Kroger Fuel Station")) {
                repository.insert(MerchantCreateRequest.builder().userId(USER_1).name(name).build());
            }

            // act
            List<Merchant> rows = repository.findAllByUserId(USER_1, "pfw", PageRequest.of(0, 20)).getContent();

            // assert & verify
            assertThat(similarOf(rows, "PFW Shell")).containsExactlyInAnyOrder(" pfw shell ", "pfw shell oil", "PFW Shell Oil Co");
            assertThat(similarOf(rows, "PFW Shell Oil Co")).containsExactlyInAnyOrder(" pfw shell ", "PFW Shell", "pfw shell oil");
            assertThat(similarOf(rows, "PFW Shell!")).isEmpty();
            assertThat(similarOf(rows, "PFW Café")).containsExactly("pfw café Bleu");
            assertThat(similarOf(rows, "PFW Kroger  Fuel")).containsExactly("PFW Kroger");
            assertThat(similarOf(rows, "PFW Kroger Fuel Station")).containsExactly("PFW Kroger");
        }

        @Test
        @DisplayName("PF-998: should keep the first three similar names in name order")
        void shouldLimitSimilarNamesToTheFirstThree() {
            // arrange
            for (String name : List.of("PFL Kroger", "PFL Kroger Pharmacy", "PFL Kroger Deli", "PFL Kroger Fuel", "PFL Kroger Bakery")) {
                repository.insert(MerchantCreateRequest.builder().userId(USER_1).name(name).build());
            }

            // act
            List<Merchant> rows = repository.findAllByUserId(USER_1, "pfl", PageRequest.of(0, 20)).getContent();

            // assert & verify
            assertThat(similarOf(rows, "PFL Kroger")).containsExactly("PFL Kroger Bakery", "PFL Kroger Deli", "PFL Kroger Fuel");
            assertThat(similarOf(rows, "PFL Kroger Deli")).containsExactly("PFL Kroger");
        }

        @Test
        @DisplayName("PF-1002: a later unfiltered page in descending order should carry its own rows' counts and similar names")
        void shouldComputeColumnsForALaterDescendingPage() {
            // arrange
            for (String name : List.of("PFP Aldi", PAGE_KROGER, PAGE_KROGER_FUEL, "PFP Publix", "PFP Target")) {
                repository.insert(MerchantCreateRequest.builder().userId(USER_1).name(name).build());
            }
            Long fuel = jdbcClient.sql("select id from merchants where user_id = :userId and name = :name")
                    .param("userId", USER_1).param("name", PAGE_KROGER_FUEL).query(Long.class).single();
            jdbcClient.sql("""
                    insert into merchant_description_links (user_id, merchant_id, description, normalized_description)
                    values (1, :id, 'KROGER FUEL 1', 'kroger fuel 1'), (1, :id, 'KROGER FUEL 2', 'kroger fuel 2')
                    """).param("id", fuel).update();
            jdbcClient.sql("insert into merchant_rules (user_id, merchant_id) values (1, :id)").param("id", fuel).update();

            // act
            Page<Merchant> page = repository.findAllByUserId(USER_1, "pfp", PageRequest.of(1, 2, Sort.by(Sort.Direction.DESC, "name")));

            // assert & verify
            assertThat(page.getTotalElements()).isEqualTo(5);
            assertThat(page.getContent()).extracting(Merchant::getName).containsExactly(PAGE_KROGER_FUEL, PAGE_KROGER);
            Merchant krogerFuel = page.getContent().get(0);
            Merchant kroger = page.getContent().get(1);
            assertThat(krogerFuel.getLinkCount()).isEqualTo(2);
            assertThat(krogerFuel.getRuleCount()).isEqualTo(1);
            assertThat(kroger.getLinkCount()).isZero();
            assertThat(kroger.getRuleCount()).isZero();
            assertThat(similarOf(page.getContent(), PAGE_KROGER)).containsExactly(PAGE_KROGER_FUEL);
            assertThat(similarOf(page.getContent(), PAGE_KROGER_FUEL)).containsExactly(PAGE_KROGER);
        }

        @Test
        @DisplayName("PF-1002: an unpaged, unfiltered list should return every merchant in name order")
        void shouldReturnEveryMerchantUnpaged() {
            // arrange
            List<String> paged = repository.findAllByUserId(USER_1, null, PageRequest.of(0, 20)).getContent().stream()
                    .map(Merchant::getName).toList();

            // act
            Page<Merchant> all = repository.findAllByUserId(USER_1, null, Pageable.unpaged());

            // assert & verify
            assertThat(all.getTotalElements()).isEqualTo(4);
            assertThat(all.getContent()).extracting(Merchant::getName).containsExactlyElementsOf(paged).hasSize(4);
        }

        @Test
        @DisplayName("PF-1003: merchants sharing a name should each land on exactly one page, in id order, with or without a filter")
        void shouldPageMerchantsThatShareANameByIdWithinTheName() {
            // arrange
            List<Long> ids = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                ids.add(repository.insert(MerchantCreateRequest.builder().userId(USER_1).name(TIED_NAME).build()));
            }
            // rewriting the first row moves it to the end of the heap, so heap order no longer matches id order
            jdbcClient.sql("update merchants set city = 'Moved' where id = :id").param("id", ids.get(0)).update();
            List<Long> descending = List.of(ids.get(2), ids.get(1), ids.get(0));

            // act
            List<Long> ascUnfiltered = idsPageByPage(null, Sort.Direction.ASC);
            List<Long> descUnfiltered = idsPageByPage(null, Sort.Direction.DESC);
            List<Long> ascFiltered = idsPageByPage(MerchantListFilter.NO_RULES, Sort.Direction.ASC);
            List<Long> descFiltered = idsPageByPage(MerchantListFilter.NO_RULES, Sort.Direction.DESC);

            // assert & verify
            assertThat(ascUnfiltered).containsExactlyElementsOf(ids);
            assertThat(descUnfiltered).containsExactlyElementsOf(descending);
            assertThat(ascFiltered).containsExactlyElementsOf(ids);
            assertThat(descFiltered).containsExactlyElementsOf(descending);
        }

        @Test
        @DisplayName("PF-986: each filter should narrow the page and its total together, alongside a search")
        void shouldFilterByWork() {
            // arrange
            Long kroger = repository.insert(MerchantCreateRequest.builder().userId(USER_1).name(FILTER_KROGER).build());
            Long fuel = repository.insert(MerchantCreateRequest.builder().userId(USER_1).name("PFF Kroger Fuel").build());
            repository.insert(MerchantCreateRequest.builder().userId(USER_1).name("PFF Lowes").build());
            jdbcClient.sql("""
                    insert into merchant_description_links (user_id, merchant_id, description, normalized_description)
                    values (1, :kroger, 'PFF KROGER #1', 'pff kroger #1')
                    """).param("kroger", kroger).update();
            jdbcClient.sql("insert into merchant_rules (user_id, merchant_id) values (1, :fuel)").param("fuel", fuel).update();
            Pageable pageable = PageRequest.of(0, 20);

            // act
            Page<Merchant> noLinks = repository.findAllByUserId(USER_1, FILTER_PREFIX, MerchantListFilter.NO_LINKS, pageable);
            Page<Merchant> noRules = repository.findAllByUserId(USER_1, FILTER_PREFIX, MerchantListFilter.NO_RULES, pageable);
            Page<Merchant> similar = repository.findAllByUserId(USER_1, FILTER_PREFIX, MerchantListFilter.SIMILAR_NAMES, pageable);
            Page<Merchant> firstSimilar = repository.findAllByUserId(USER_1, FILTER_PREFIX, MerchantListFilter.SIMILAR_NAMES, PageRequest.of(0, 1));

            // assert & verify
            assertEquals(List.of("PFF Kroger Fuel", "PFF Lowes"), names(noLinks));
            assertEquals(2, noLinks.getTotalElements());
            assertEquals(List.of(FILTER_KROGER, "PFF Lowes"), names(noRules));
            assertEquals(List.of(FILTER_KROGER, "PFF Kroger Fuel"), names(similar));
            assertEquals(2, firstSimilar.getTotalElements());
            assertEquals(List.of(FILTER_KROGER), names(firstSimilar));
        }

        @Test
        @DisplayName("PF-986: a filter with no search should cover every merchant the user has, and only theirs")
        void shouldFilterWithoutSearch() {
            // arrange
            long unlinked = repository.findAllByUserId(USER_1, null, PageRequest.of(0, 500)).getContent().stream()
                    .filter(m -> m.getLinkCount() == 0).count();

            // act
            Page<Merchant> noLinks = repository.findAllByUserId(USER_1, null, MerchantListFilter.NO_LINKS, PageRequest.of(0, 50));

            // assert & verify
            assertTrue(unlinked > 0);
            assertEquals(unlinked, noLinks.getTotalElements());
            assertTrue(noLinks.getContent().stream().allMatch(m -> m.getUserId().equals(USER_1) && m.getLinkCount() == 0));
        }

        @Test
        @DisplayName("PF-845: should also match a case-insensitive search term against city")
        void shouldFindAllByUserIdWithSearchByCity() {
            // arrange
            repository.insert(MerchantCreateRequest.builder()
                    .userId(USER_1).name("PF-845 City Search Merchant").city("Roswell").build());

            // act
            Page<Merchant> result = repository.findAllByUserId(USER_1, "roswell", PageRequest.of(0, 20));

            // assert & verify
            assertEquals(1, result.getTotalElements());
            assertEquals("PF-845 City Search Merchant", result.getContent().get(0).getName());
        }

        @Test
        @DisplayName("PF-220: should find a merchant by id when the requesting user owns it")
        void shouldFindByIdAndUserId() {
            // act
            Optional<Merchant> result = repository.findByIdAndUserId(MERCHANT_CAFE, USER_1);

            // assert & verify
            assertTrue(result.isPresent());
            assertEquals(MERCHANT_NAME_CAFE, result.get().getName());
        }

        @Test
        @DisplayName("PF-220: should not find another user's merchant via findByIdAndUserId")
        void shouldNotFindAnotherUsersMerchantByIdAndUserId() {
            // act
            Optional<Merchant> result = repository.findByIdAndUserId(MERCHANT_CAFE, USER_2);

            // assert & verify
            assertTrue(result.isEmpty());
        }

        /** Reads the tied merchants one per page, so each page's pick decides which one comes next. */
        private List<Long> idsPageByPage(MerchantListFilter filter, Sort.Direction direction) {
            List<Long> seen = new ArrayList<>();
            for (int page = 0; page < 3; page++) {
                repository.findAllByUserId(USER_1, TIED_SEARCH, filter, PageRequest.of(page, 1, Sort.by(direction, "name")))
                        .getContent().forEach(m -> seen.add(m.getId()));
            }
            return seen;
        }
    }

    /** {@code findMerchantTotals} sums real baseline transaction amounts per merchant over a date range, resolved correctly back to the merchant's own display name and id. */
    @Nested
    @DisplayName("Aggregations")
    class AggregationTests {
        @Test
        @DisplayName("should calculate merchant totals from baseline transactions")
        void shouldFindMerchantTotals() {
            // arrange
            // From baseline: USER_1 has Grocery Run transactions at Whole Foods (ID 1)
            OffsetDateTime start = LocalDate.of(2025, 9, 1).atStartOfDay().atOffset(ZoneOffset.UTC);
            OffsetDateTime end = LocalDate.of(2026, 3, 31).atTime(23, 59, 59).atOffset(ZoneOffset.UTC);

            // act
            List<MerchantBreakdownDto> result = repository.findMerchantTotals(USER_1, start, end);

            // assert & verify
            assertFalse(result.isEmpty());
            MerchantBreakdownDto breakdown = result.stream()
                    .filter(b -> "Whole Foods".equals(b.displayName()))
                    .findFirst()
                    .orElseThrow();

            assertEquals(MERCHANT_WHOLE_FOODS, breakdown.representativeMerchantId());
            assertTrue(breakdown.total().compareTo(BigDecimal.ZERO) > 0);
        }
    }

    /**
     * {@code insert} round-trips every location field (PF-845: {@code city}/{@code state}/
     * {@code postalCode}/{@code country}), leaving them null when omitted; {@code update}/
     * {@code delete} are both scoped to the merchant's owning user at the SQL level -- a
     * wrong-user call (PF-220/PF-845) affects zero rows and leaves the record completely
     * untouched, rather than throwing or silently succeeding.
     */
    @Nested
    @DisplayName("Write Operations")
    class WriteTests {
        @Test
        @DisplayName("should insert a new user-owned merchant")
        void shouldInsert() {
            // arrange
            MerchantCreateRequest request = MerchantCreateRequest.builder()
                    .userId(USER_1)
                    .name("New Shop")
                    .build();

            // act
            Long id = repository.insert(request);

            // assert & verify
            assertNotNull(id);
            assertTrue(id > 0);
            Merchant inserted = repository.findById(id).orElseThrow();
            assertEquals("New Shop", inserted.getName());
            assertNull(inserted.getCity());
        }

        @Test
        @DisplayName("PF-845: should insert and round-trip every location field")
        void shouldInsertWithLocation() {
            // arrange
            MerchantCreateRequest request = MerchantCreateRequest.builder()
                    .userId(USER_1)
                    .name("Located Shop")
                    .city(CITY_ATLANTA)
                    .state("GA")
                    .postalCode("30301")
                    .country("USA")
                    .build();

            // act
            Long id = repository.insert(request);

            // assert & verify
            Merchant inserted = repository.findById(id).orElseThrow();
            assertEquals(CITY_ATLANTA, inserted.getCity());
            assertEquals("GA", inserted.getState());
            assertEquals("30301", inserted.getPostalCode());
            assertEquals("USA", inserted.getCountry());
        }

        @Test
        @DisplayName("should update an existing merchant's name and location")
        void shouldUpdate() {
            // arrange
            MerchantUpdateRequest request = MerchantUpdateRequest.builder()
                    .id(MERCHANT_CAFE)
                    .name("Updated Cafe")
                    .city(CITY_ATLANTA)
                    .build();

            // act
            int rows = repository.update(request, USER_1);

            // assert & verify
            assertEquals(1, rows);
            Merchant updated = repository.findById(MERCHANT_CAFE).orElseThrow();
            assertEquals("Updated Cafe", updated.getName());
            assertEquals(CITY_ATLANTA, updated.getCity());
        }

        @Test
        @DisplayName("PF-220: should affect 0 rows, and not modify the record, when called with a userId that "
                + "doesn't own the merchant")
        void shouldNotUpdateAnotherUsersMerchant() {
            // arrange
            MerchantUpdateRequest request = MerchantUpdateRequest.builder()
                    .id(MERCHANT_CAFE)
                    .name("Malicious Rename")
                    .build();

            // act
            int rows = repository.update(request, USER_2);

            // assert & verify
            assertEquals(0, rows);
            Merchant unchanged = repository.findById(MERCHANT_CAFE).orElseThrow();
            assertEquals(MERCHANT_NAME_CAFE, unchanged.getName());
        }

        @Test
        @DisplayName("should hard delete a merchant")
        void shouldDelete() {
            // act
            int rows = repository.delete(MERCHANT_CAFE, USER_1);

            // assert & verify
            assertEquals(1, rows);
            assertTrue(repository.findById(MERCHANT_CAFE).isEmpty());
        }

        @Test
        @DisplayName("PF-845: should affect 0 rows, and not delete the record, when called with a userId "
                + "that doesn't own the merchant")
        void shouldNotDeleteAnotherUsersMerchant() {
            // act
            int rows = repository.delete(MERCHANT_CAFE, USER_2);

            // assert & verify
            assertEquals(0, rows);
            assertTrue(repository.findById(MERCHANT_CAFE).isPresent());
        }
    }

    /** the similar names the list returned for the merchant called {@code name}. */
    private static List<String> similarOf(List<Merchant> rows, String name) {
        return rows.stream().filter(m -> m.getName().equals(name)).findFirst().orElseThrow().getSimilarNames();
    }

    /** the names on a page, in order. */
    private static List<String> names(Page<Merchant> page) {
        return page.getContent().stream().map(Merchant::getName).toList();
    }
}
