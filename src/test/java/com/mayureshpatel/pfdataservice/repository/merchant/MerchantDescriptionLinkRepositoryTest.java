package com.mayureshpatel.pfdataservice.repository.merchant;

import com.mayureshpatel.pfdataservice.domain.merchant.MerchantDescriptionLink;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantCreateRequest;
import com.mayureshpatel.pfdataservice.repository.BaseRepositoryTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@Import({MerchantDescriptionLinkRepository.class, MerchantRepository.class})
@DisplayName("MerchantDescriptionLinkRepository Integration Tests (PostgreSQL)")
class MerchantDescriptionLinkRepositoryTest extends BaseRepositoryTest {

    @Autowired
    private MerchantDescriptionLinkRepository repository;

    @Autowired
    private MerchantRepository merchantRepository;

    @Autowired
    private JdbcClient jdbcClient;

    private static final Long USER_1 = 1L;
    private static final String DESCRIPTION_ORIGINAL = "LOCAL CAFE";
    private static final String DESCRIPTION_NORMALIZED = "local cafe";
    private static final Long USER_2 = 2L;
    private static final Long MERCHANT_CAFE = 4L;

    @Nested
    @DisplayName("findMerchantsByNormalizedDescriptions")
    class FindMerchantsByNormalizedDescriptionsTests {

        @Test
        @DisplayName("should return the merchant for each linked description and nothing for an unlinked one")
        void shouldReturnMerchants() {
            repository.upsert(USER_1, MERCHANT_CAFE, DESCRIPTION_ORIGINAL, DESCRIPTION_NORMALIZED);

            Map<String, com.mayureshpatel.pfdataservice.domain.merchant.Merchant> result =
                    repository.findMerchantsByNormalizedDescriptions(USER_1, List.of(DESCRIPTION_NORMALIZED, "nothing"));

            assertEquals(1, result.size());
            assertEquals(MERCHANT_CAFE, result.get(DESCRIPTION_NORMALIZED).getId());
            assertEquals("My Favorite Cafe", result.get(DESCRIPTION_NORMALIZED).getName());
        }

        @Test
        @DisplayName("should not return another user's link and should return empty for no keys")
        void shouldBeUserScoped() {
            repository.upsert(USER_1, MERCHANT_CAFE, DESCRIPTION_ORIGINAL, DESCRIPTION_NORMALIZED);

            assertTrue(repository.findMerchantsByNormalizedDescriptions(USER_2, List.of(DESCRIPTION_NORMALIZED)).isEmpty());
            assertTrue(repository.findMerchantsByNormalizedDescriptions(USER_1, List.of()).isEmpty());
        }
    }

    @Nested
    @DisplayName("findMerchantIdsByNormalizedDescriptions")
    class FindMerchantIdsByNormalizedDescriptionsTests {

        @Test
        @DisplayName("should return the linked merchant id for a matching normalized description")
        void shouldReturnMatch() {
            repository.upsert(USER_1, MERCHANT_CAFE, DESCRIPTION_ORIGINAL, DESCRIPTION_NORMALIZED);

            Map<String, Long> result = repository.findMerchantIdsByNormalizedDescriptions(USER_1, List.of(DESCRIPTION_NORMALIZED));

            assertEquals(MERCHANT_CAFE, result.get(DESCRIPTION_NORMALIZED));
        }

        @Test
        @DisplayName("PF-845: a description with no link is simply absent from the result, not an error")
        void shouldOmitUnmatchedDescriptions() {
            Map<String, Long> result = repository.findMerchantIdsByNormalizedDescriptions(USER_1, List.of("no such link"));

            assertTrue(result.isEmpty());
        }

        @Test
        @DisplayName("should not return another user's link")
        void shouldNotReturnAnotherUsersLink() {
            repository.upsert(USER_1, MERCHANT_CAFE, DESCRIPTION_ORIGINAL, DESCRIPTION_NORMALIZED);

            Map<String, Long> result = repository.findMerchantIdsByNormalizedDescriptions(USER_2, List.of(DESCRIPTION_NORMALIZED));

            assertTrue(result.isEmpty());
        }

        @Test
        @DisplayName("should return an empty map and never query when given no descriptions")
        void shouldReturnEmptyForNoDescriptions() {
            Map<String, Long> result = repository.findMerchantIdsByNormalizedDescriptions(USER_1, List.of());

            assertTrue(result.isEmpty());
        }
    }

    @Nested
    @DisplayName("upsert")
    class UpsertTests {

        @Test
        @DisplayName("should create a new link")
        void shouldCreateNewLink() {
            repository.upsert(USER_1, MERCHANT_CAFE, DESCRIPTION_ORIGINAL, DESCRIPTION_NORMALIZED);

            List<MerchantDescriptionLink> links = repository.findByMerchantIdAndUserId(MERCHANT_CAFE, USER_1);
            assertEquals(1, links.size());
            assertEquals(DESCRIPTION_ORIGINAL, links.get(0).getDescription());
        }

        @Test
        @DisplayName("PF-845: should overwrite (last-write-wins) rather than error when re-linking an "
                + "already-linked normalized description")
        void shouldOverwriteExistingLink() {
            Long otherMerchantId = merchantRepository.insert(
                    MerchantCreateRequest.builder().userId(USER_1).name("Other Cafe").build());
            repository.upsert(USER_1, MERCHANT_CAFE, DESCRIPTION_ORIGINAL, DESCRIPTION_NORMALIZED);

            repository.upsert(USER_1, otherMerchantId, "Local Cafe", DESCRIPTION_NORMALIZED);

            List<MerchantDescriptionLink> cafeLinks = repository.findByMerchantIdAndUserId(MERCHANT_CAFE, USER_1);
            List<MerchantDescriptionLink> otherLinks = repository.findByMerchantIdAndUserId(otherMerchantId, USER_1);
            assertTrue(cafeLinks.isEmpty());
            assertEquals(1, otherLinks.size());
            assertEquals("Local Cafe", otherLinks.get(0).getDescription());
        }
    }

    @Nested
    @DisplayName("findByIdAndUserId")
    class FindByIdAndUserIdTests {

        @Test
        @DisplayName("should find an owned link")
        void shouldFindOwnedLink() {
            repository.upsert(USER_1, MERCHANT_CAFE, DESCRIPTION_ORIGINAL, DESCRIPTION_NORMALIZED);
            Long linkId = repository.findByMerchantIdAndUserId(MERCHANT_CAFE, USER_1).get(0).getId();

            Optional<MerchantDescriptionLink> result = repository.findByIdAndUserId(linkId, USER_1);

            assertTrue(result.isPresent());
            assertEquals(DESCRIPTION_ORIGINAL, result.get().getDescription());
        }

        @Test
        @DisplayName("should not find another user's link")
        void shouldNotFindAnotherUsersLink() {
            repository.upsert(USER_1, MERCHANT_CAFE, DESCRIPTION_ORIGINAL, DESCRIPTION_NORMALIZED);
            Long linkId = repository.findByMerchantIdAndUserId(MERCHANT_CAFE, USER_1).get(0).getId();

            Optional<MerchantDescriptionLink> result = repository.findByIdAndUserId(linkId, USER_2);

            assertTrue(result.isEmpty());
        }
    }

    @Nested
    @DisplayName("deleteByIdAndUserId")
    class DeleteByIdAndUserIdTests {

        @Test
        @DisplayName("should delete an owned link")
        void shouldDeleteOwnedLink() {
            repository.upsert(USER_1, MERCHANT_CAFE, DESCRIPTION_ORIGINAL, DESCRIPTION_NORMALIZED);
            Long linkId = repository.findByMerchantIdAndUserId(MERCHANT_CAFE, USER_1).get(0).getId();

            int rows = repository.deleteByIdAndUserId(linkId, USER_1);

            assertEquals(1, rows);
            assertTrue(repository.findByIdAndUserId(linkId, USER_1).isEmpty());
        }

        @Test
        @DisplayName("should affect 0 rows, and not delete the record, when called with a userId that "
                + "doesn't own the link")
        void shouldNotDeleteAnotherUsersLink() {
            repository.upsert(USER_1, MERCHANT_CAFE, DESCRIPTION_ORIGINAL, DESCRIPTION_NORMALIZED);
            Long linkId = repository.findByMerchantIdAndUserId(MERCHANT_CAFE, USER_1).get(0).getId();

            int rows = repository.deleteByIdAndUserId(linkId, USER_2);

            assertEquals(0, rows);
            assertTrue(repository.findByIdAndUserId(linkId, USER_1).isPresent());
        }
    }

    @Nested
    @DisplayName("findByMerchantIdAndUserId")
    class FindByMerchantIdAndUserIdTests {

        @Test
        @DisplayName("should return every link for the merchant, oldest first")
        void shouldReturnLinksOldestFirst() {
            repository.upsert(USER_1, MERCHANT_CAFE, DESCRIPTION_ORIGINAL, DESCRIPTION_NORMALIZED);
            repository.upsert(USER_1, MERCHANT_CAFE, "LOCAL CAFE DOWNTOWN", "local cafe downtown");

            List<MerchantDescriptionLink> result = repository.findByMerchantIdAndUserId(MERCHANT_CAFE, USER_1);

            assertEquals(2, result.size());
            assertTrue(result.get(0).getId() < result.get(1).getId());
        }

        @Test
        @DisplayName("should return an empty list when the merchant has no links")
        void shouldReturnEmptyWhenNoLinks() {
            List<MerchantDescriptionLink> result = repository.findByMerchantIdAndUserId(MERCHANT_CAFE, USER_1);

            assertTrue(result.isEmpty());
        }
    }

    @Nested
    @DisplayName("undo guards (PF-980)")
    class UndoGuardTests {

        private static final Long MERCHANT_SHELL = 3L;

        private Long linkedMerchant(Long userId) {
            return repository.findMerchantIdsByNormalizedDescriptions(userId, List.of(DESCRIPTION_NORMALIZED)).get(DESCRIPTION_NORMALIZED);
        }

        @Test
        @DisplayName("repointIfCurrent should move a link back while it still points at the applied merchant")
        void repoint_shouldMoveBack() {
            repository.upsert(USER_1, MERCHANT_CAFE, DESCRIPTION_ORIGINAL, DESCRIPTION_NORMALIZED);

            int changed = repository.repointIfCurrent(USER_1, DESCRIPTION_NORMALIZED, MERCHANT_CAFE, MERCHANT_SHELL);

            assertEquals(1, changed);
            assertEquals(MERCHANT_SHELL, linkedMerchant(USER_1));
        }

        @Test
        @DisplayName("repointIfCurrent should leave a link that now points elsewhere")
        void repoint_shouldSkipChangedLink() {
            repository.upsert(USER_1, 2L, DESCRIPTION_ORIGINAL, DESCRIPTION_NORMALIZED);

            int changed = repository.repointIfCurrent(USER_1, DESCRIPTION_NORMALIZED, MERCHANT_CAFE, MERCHANT_SHELL);

            assertEquals(0, changed);
            assertEquals(2L, linkedMerchant(USER_1));
        }

        @Test
        @DisplayName("repointIfCurrent should not point a link at another user's merchant")
        void repoint_shouldRejectForeignPrevious() {
            Long foreign = jdbcClient.sql("insert into merchants (user_id, name) values (2, 'Not Yours') returning id")
                    .query(Long.class).single();
            repository.upsert(USER_1, MERCHANT_CAFE, DESCRIPTION_ORIGINAL, DESCRIPTION_NORMALIZED);

            int changed = repository.repointIfCurrent(USER_1, DESCRIPTION_NORMALIZED, MERCHANT_CAFE, foreign);

            assertEquals(0, changed);
            assertEquals(MERCHANT_CAFE, linkedMerchant(USER_1));
        }

        @Test
        @DisplayName("deleteIfCurrent should remove only a link still pointing at the applied merchant, for that user")
        void delete_shouldBeGuarded() {
            repository.upsert(USER_1, MERCHANT_CAFE, DESCRIPTION_ORIGINAL, DESCRIPTION_NORMALIZED);

            int wrongMerchant = repository.deleteIfCurrent(USER_1, DESCRIPTION_NORMALIZED, MERCHANT_SHELL);
            int wrongUser = repository.deleteIfCurrent(USER_2, DESCRIPTION_NORMALIZED, MERCHANT_CAFE);
            int removed = repository.deleteIfCurrent(USER_1, DESCRIPTION_NORMALIZED, MERCHANT_CAFE);

            assertEquals(0, wrongMerchant);
            assertEquals(0, wrongUser);
            assertEquals(1, removed);
            assertNull(linkedMerchant(USER_1));
        }
    }
}
