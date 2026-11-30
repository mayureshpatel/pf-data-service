package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.domain.merchant.MerchantListFilter;
import com.mayureshpatel.pfdataservice.domain.merchant.MerchantDescriptionLink;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantCreateRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantDescriptionLinkDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantSuggestionDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantUpdateRequest;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantDescriptionLinkRepository;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Verifies {@code MerchantService}'s post-PF-845 CRUD and description-link matching, one {@code @Nested} class per method below -- merchants are now identified purely by their own name/location fields, matched to raw statement descriptions via an explicit user-managed link table rather than any auto-create-on-import mechanism. */
@ExtendWith(MockitoExtension.class)
@DisplayName("MerchantService Unit Tests")
class MerchantServiceTest {

    private static final String COFFEE = "COFFEE";
    @Mock
    private MerchantRepository merchantRepository;

    @Mock
    private MerchantDescriptionLinkRepository descriptionLinkRepository;

    @Mock
    private com.mayureshpatel.pfdataservice.repository.recurring_history.RecurringTransactionRepository recurringRepository;

    @InjectMocks
    private MerchantService merchantService;

    private static final Long USER_ID = 1L;
    private static final String NORMALIZED_STARBUCKS = "starbucks #1";
    private static final String RAW_STARBUCKS_PADDED = "  STARBUCKS   #1  ";
    private static final String DISPLAY_STARBUCKS = "STARBUCKS #1";
    private static final String KROGER = "Kroger";

    /** {@code getAllMerchants} maps every repository row to a {@link MerchantDto}, passing the optional search term (PF-320), the work filter (PF-986) and {@link Pageable} straight through unmodified. */
    @Nested
    @DisplayName("getAllMerchants")
    class GetAllMerchantsTests {

        @Test
        @DisplayName("should map every repository result to a MerchantDto")
        void shouldMapRepositoryResultsToDtos() {
            // arrange
            Merchant merchant = Merchant.builder().id(1L).userId(USER_ID).name("Target")
                    .linkCount(2).ruleCount(1).transactionCount(40).similarNames(List.of("Target Optical")).build();
            Pageable pageable = PageRequest.of(0, 20);
            when(merchantRepository.findAllByUserId(USER_ID, null, null, pageable))
                    .thenReturn(new PageImpl<>(List.of(merchant), pageable, 1));

            // act
            Page<MerchantDto> result = merchantService.getAllMerchants(USER_ID, null, null, pageable);

            // assert & verify
            assertEquals(1, result.getContent().size());
            MerchantDto dto = result.getContent().get(0);
            assertEquals(1L, dto.id());
            assertEquals("Target", dto.name());
            assertEquals(2, dto.linkCount());
            assertEquals(1, dto.ruleCount());
            assertEquals(40, dto.transactionCount());
            assertEquals(List.of("Target Optical"), dto.similarNames());
        }

        @Test
        @DisplayName("PF-320, PF-986: should pass the search term and filter through to the repository unchanged")
        void shouldPassSearchTermThrough() {
            // arrange
            Pageable pageable = PageRequest.of(0, 20);
            when(merchantRepository.findAllByUserId(USER_ID, "target", MerchantListFilter.NO_RULES, pageable))
                    .thenReturn(new PageImpl<>(List.of(), pageable, 0));

            // act
            merchantService.getAllMerchants(USER_ID, "target", MerchantListFilter.NO_RULES, pageable);

            // assert & verify
            verify(merchantRepository).findAllByUserId(USER_ID, "target", MerchantListFilter.NO_RULES, pageable);
        }
    }

    /** {@code createMerchant} always inserts with the authenticated caller's own {@code userId}, overriding whatever value the request body happens to carry -- never trusting client-supplied ownership. */
    @Nested
    @DisplayName("createMerchant")
    class CreateMerchantTests {

        @Test
        @DisplayName("should insert with the given name/location and return the new id")
        void shouldInsertAndReturnId() {
            // arrange
            MerchantCreateRequest request = MerchantCreateRequest.builder()
                    .userId(USER_ID).name("Trader Joe's").city("Atlanta").build();
            when(merchantRepository.insert(any(MerchantCreateRequest.class))).thenReturn(42L);

            // act
            Long result = merchantService.createMerchant(USER_ID, request);

            // assert & verify
            assertEquals(42L, result);
        }

        @Test
        @DisplayName("should always insert with userId from the authenticated caller, not whatever the request carries")
        void shouldOverrideUserIdFromCaller() {
            // arrange -- request claims a different user; the service must not trust that
            MerchantCreateRequest request = MerchantCreateRequest.builder()
                    .userId(999L).name("Trader Joe's").build();
            when(merchantRepository.insert(any(MerchantCreateRequest.class))).thenReturn(42L);

            // act
            merchantService.createMerchant(USER_ID, request);

            // assert & verify
            ArgumentCaptor<MerchantCreateRequest> captor = ArgumentCaptor.forClass(MerchantCreateRequest.class);
            verify(merchantRepository).insert(captor.capture());
            assertEquals(USER_ID, captor.getValue().getUserId());
            assertEquals("Trader Joe's", captor.getValue().getName());
        }
    }

    /** {@code updateMerchant} re-checks ownership itself via a user-scoped {@code findByIdAndUserId} lookup -- deliberate defense-in-depth even though {@code @PreAuthorize} is also expected to enforce this -- throwing {@link ResourceNotFoundException} and never calling {@code update()} for a merchant that isn't the caller's. */
    @Nested
    @DisplayName("updateMerchant")
    class UpdateMerchantTests {

        @Test
        @DisplayName("should update an owned merchant and return the affected row count")
        void shouldUpdateOwnedMerchant() {
            // arrange
            MerchantUpdateRequest request = MerchantUpdateRequest.builder().id(7L).name("Corrected Name").build();
            Merchant owned = Merchant.builder().id(7L).userId(USER_ID).name("Starbucks").build();
            when(merchantRepository.findByIdAndUserId(7L, USER_ID)).thenReturn(Optional.of(owned));
            when(merchantRepository.update(request, USER_ID)).thenReturn(1);

            // act
            int result = merchantService.updateMerchant(USER_ID, request);

            // assert & verify
            assertEquals(1, result);
            verify(merchantRepository).update(request, USER_ID);
        }

        @Test
        @DisplayName("should throw, and never call update(), for a merchant not owned by the requesting user "
                + "-- defense-in-depth even if @PreAuthorize is somehow bypassed")
        void shouldThrowForUnownedMerchant() {
            // arrange
            MerchantUpdateRequest request = MerchantUpdateRequest.builder().id(7L).name("Corrected Name").build();
            when(merchantRepository.findByIdAndUserId(7L, USER_ID)).thenReturn(Optional.empty());

            // act & assert & verify
            assertThrows(ResourceNotFoundException.class, () -> merchantService.updateMerchant(USER_ID, request));
            verify(merchantRepository, never()).update(any(), any());
        }
    }

    /** {@code deleteMerchant} enforces the same defense-in-depth ownership re-check as {@link UpdateMerchantTests} before deleting. */
    @Nested
    @DisplayName("deleteMerchant")
    class DeleteMerchantTests {

        @Test
        @DisplayName("should delete an owned merchant")
        void shouldDeleteOwnedMerchant() {
            // arrange
            Merchant owned = Merchant.builder().id(7L).userId(USER_ID).name("Starbucks").build();
            when(merchantRepository.findByIdAndUserId(7L, USER_ID)).thenReturn(Optional.of(owned));

            // act
            merchantService.deleteMerchant(USER_ID, 7L);

            // assert & verify
            verify(merchantRepository).delete(7L, USER_ID);
        }

        @Test
        @DisplayName("PF-884: should refuse, with a clear message, while an active recurring item uses the merchant")
        void shouldRefuseWhileUsedByRecurringItem() {
            // arrange
            Merchant owned = Merchant.builder().id(7L).userId(USER_ID).name("Netflix").build();
            when(merchantRepository.findByIdAndUserId(7L, USER_ID)).thenReturn(Optional.of(owned));
            when(recurringRepository.countActiveByMerchantId(7L, USER_ID)).thenReturn(1L);

            // act
            IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> merchantService.deleteMerchant(USER_ID, 7L));

            // assert & verify
            assertTrue(thrown.getMessage().contains("recurring"));
            verify(merchantRepository, never()).delete(any(), any());
        }

        @Test
        @DisplayName("PF-884: should purge the merchant's already-deleted recurring rows before deleting it")
        void shouldPurgeSoftDeletedRecurringRows() {
            // arrange
            Merchant owned = Merchant.builder().id(7L).userId(USER_ID).name("Netflix").build();
            when(merchantRepository.findByIdAndUserId(7L, USER_ID)).thenReturn(Optional.of(owned));
            when(recurringRepository.countActiveByMerchantId(7L, USER_ID)).thenReturn(0L);

            // act
            merchantService.deleteMerchant(USER_ID, 7L);

            // assert & verify
            org.mockito.InOrder order = org.mockito.Mockito.inOrder(recurringRepository, merchantRepository);
            order.verify(recurringRepository).purgeDeletedByMerchantId(7L, USER_ID);
            order.verify(merchantRepository).delete(7L, USER_ID);
        }

        @Test
        @DisplayName("should throw, and never call delete(), for a merchant not owned by the requesting user")
        void shouldThrowForUnownedMerchant() {
            // arrange
            when(merchantRepository.findByIdAndUserId(7L, USER_ID)).thenReturn(Optional.empty());

            // act & assert & verify
            assertThrows(ResourceNotFoundException.class, () -> merchantService.deleteMerchant(USER_ID, 7L));
            verify(merchantRepository, never()).delete(any(), any());
        }
    }

    /** {@code findMatchingMerchantId} looks up a single raw description's merchant link and returns it wrapped in an {@code Optional}; a PF-845 case: when no link exists, it returns empty and -- unlike the pre-PF-845 auto-create behavior -- never inserts a new merchant on the caller's behalf. */
    @Nested
    @DisplayName("findMatchingMerchantId")
    class FindMatchingMerchantIdTests {

        @Test
        @DisplayName("should return the linked merchant's id when a link exists")
        void shouldReturnMatchWhenLinkExists() {
            // arrange
            when(descriptionLinkRepository.findMerchantIdsByNormalizedDescriptions(USER_ID, List.of(NORMALIZED_STARBUCKS)))
                    .thenReturn(Map.of(NORMALIZED_STARBUCKS, 99L));

            // act
            Optional<Long> result = merchantService.findMatchingMerchantId(USER_ID, DISPLAY_STARBUCKS);

            // assert & verify
            assertEquals(Optional.of(99L), result);
        }

        @Test
        @DisplayName("PF-845: should return empty, never create anything, when no link exists")
        void shouldReturnEmptyWhenNoLinkExists() {
            // arrange
            when(descriptionLinkRepository.findMerchantIdsByNormalizedDescriptions(USER_ID, List.of("unknown store")))
                    .thenReturn(Map.of());

            // act
            Optional<Long> result = merchantService.findMatchingMerchantId(USER_ID, "Unknown Store");

            // assert & verify
            assertTrue(result.isEmpty());
            verify(merchantRepository, never()).insert(any(MerchantCreateRequest.class));
        }
    }

    /**
     * The batch overload of {@code findMatchingMerchantId} resolves as many descriptions as it can
     * in one repository call; an unlinked description (PF-845) is simply absent from the result
     * map rather than an error or a triggered auto-create, an empty input list short-circuits
     * without touching the repository at all, and two raw descriptions differing only by casing or
     * whitespace both resolve to the same link via normalization before the lookup.
     */
    @Nested
    @DisplayName("findMatchingMerchantIds (batch)")
    class FindMatchingMerchantIdsBatchTests {

        @Test
        @DisplayName("should resolve descriptions that have a link and never create anything")
        void shouldResolveLinkedDescriptionsOnly() {
            // arrange
            List<String> descriptions = List.of(DISPLAY_STARBUCKS, "TARGET #2");
            when(descriptionLinkRepository.findMerchantIdsByNormalizedDescriptions(USER_ID, List.of(NORMALIZED_STARBUCKS, "target #2")))
                    .thenReturn(Map.of(NORMALIZED_STARBUCKS, 1L, "target #2", 2L));

            // act
            Map<String, Long> result = merchantService.findMatchingMerchantIds(USER_ID, descriptions);

            // assert & verify
            assertEquals(Map.of(DISPLAY_STARBUCKS, 1L, "TARGET #2", 2L), result);
            verify(merchantRepository, never()).insert(any(MerchantCreateRequest.class));
        }

        @Test
        @DisplayName("PF-845: a description with no link is simply absent from the result, not an error")
        void shouldOmitUnlinkedDescriptions() {
            // arrange
            List<String> descriptions = List.of(DISPLAY_STARBUCKS, "UNKNOWN STORE");
            when(descriptionLinkRepository.findMerchantIdsByNormalizedDescriptions(USER_ID, List.of(NORMALIZED_STARBUCKS, "unknown store")))
                    .thenReturn(Map.of(NORMALIZED_STARBUCKS, 1L));

            // act
            Map<String, Long> result = merchantService.findMatchingMerchantIds(USER_ID, descriptions);

            // assert & verify
            assertEquals(Map.of(DISPLAY_STARBUCKS, 1L), result);
            assertFalse(result.containsKey("UNKNOWN STORE"));
        }

        @Test
        @DisplayName("should return an empty map and never touch the repository when given no descriptions")
        void shouldReturnEmptyMapForNoDescriptions() {
            // arrange & act
            Map<String, Long> result = merchantService.findMatchingMerchantIds(USER_ID, List.of());

            // assert & verify
            assertTrue(result.isEmpty());
            verify(descriptionLinkRepository, never()).findMerchantIdsByNormalizedDescriptions(any(), any());
        }

        @Test
        @DisplayName("PF-845: two raw descriptions that differ only by case or whitespace match the same link")
        void shouldCollapseFormattingVariantsToOneMatch() {
            // arrange
            List<String> descriptions = List.of("STARBUCKS #100", "starbucks   #100");
            when(descriptionLinkRepository.findMerchantIdsByNormalizedDescriptions(USER_ID, List.of("starbucks #100")))
                    .thenReturn(Map.of("starbucks #100", 9L));

            // act
            Map<String, Long> result = merchantService.findMatchingMerchantIds(USER_ID, descriptions);

            // assert & verify
            assertEquals(9L, result.get("STARBUCKS #100"));
            assertEquals(9L, result.get("starbucks   #100"));
        }
    }

    /** {@code recordDescriptionLink} upserts using the light-normalized form of the description as the lookup key, while still storing the original raw description on the link row. */
    @Nested
    @DisplayName("recordDescriptionLink")
    class RecordDescriptionLinkTests {

        @Test
        @DisplayName("should upsert with the light-normalized description as the lookup key")
        void shouldUpsertWithNormalizedKey() {
            // act
            merchantService.recordDescriptionLink(USER_ID, 7L, RAW_STARBUCKS_PADDED);

            // assert & verify
            verify(descriptionLinkRepository).upsert(USER_ID, 7L, RAW_STARBUCKS_PADDED, NORMALIZED_STARBUCKS);
        }
    }

    /** {@code getDescriptionLinks} requires the merchant to be owned by the caller ({@link ResourceNotFoundException} otherwise) before mapping every linked description to a {@link MerchantDescriptionLinkDto}. */
    @Nested
    @DisplayName("getDescriptionLinks")
    class GetDescriptionLinksTests {

        @Test
        @DisplayName("should map every linked description to a DTO for an owned merchant")
        void shouldReturnLinksAsDtos() {
            // arrange
            Merchant owned = Merchant.builder().id(7L).userId(USER_ID).name("Starbucks").build();
            when(merchantRepository.findByIdAndUserId(7L, USER_ID)).thenReturn(Optional.of(owned));
            MerchantDescriptionLink link = MerchantDescriptionLink.builder()
                    .id(1L).userId(USER_ID).merchantId(7L).description(DISPLAY_STARBUCKS).build();
            when(descriptionLinkRepository.findByMerchantIdAndUserId(7L, USER_ID)).thenReturn(List.of(link));

            // act
            List<MerchantDescriptionLinkDto> result = merchantService.getDescriptionLinks(USER_ID, 7L);

            // assert & verify
            assertEquals(1, result.size());
            assertEquals(DISPLAY_STARBUCKS, result.get(0).description());
        }

        @Test
        @DisplayName("should throw for a merchant not owned by the requesting user")
        void shouldThrowForUnownedMerchant() {
            // arrange
            when(merchantRepository.findByIdAndUserId(7L, USER_ID)).thenReturn(Optional.empty());

            // act & assert & verify
            assertThrows(ResourceNotFoundException.class, () -> merchantService.getDescriptionLinks(USER_ID, 7L));
        }
    }

    /** {@code deleteDescriptionLink} requires the link itself to be owned by the caller ({@link ResourceNotFoundException} otherwise, checked directly against the link row rather than via its merchant) before deleting. */
    @Nested
    @DisplayName("deleteDescriptionLink")
    class DeleteDescriptionLinkTests {

        @Test
        @DisplayName("should delete an owned link")
        void shouldDeleteOwnedLink() {
            // arrange
            MerchantDescriptionLink link = MerchantDescriptionLink.builder()
                    .id(1L).userId(USER_ID).merchantId(7L).description(DISPLAY_STARBUCKS).build();
            when(descriptionLinkRepository.findByIdAndUserId(1L, USER_ID)).thenReturn(Optional.of(link));

            // act
            merchantService.deleteDescriptionLink(USER_ID, 1L);

            // assert & verify
            verify(descriptionLinkRepository).deleteByIdAndUserId(1L, USER_ID);
        }

        @Test
        @DisplayName("should throw, and never call delete(), for a link not owned by the requesting user")
        void shouldThrowForUnownedLink() {
            // arrange
            when(descriptionLinkRepository.findByIdAndUserId(1L, USER_ID)).thenReturn(Optional.empty());

            // act & assert & verify
            assertThrows(ResourceNotFoundException.class, () -> merchantService.deleteDescriptionLink(USER_ID, 1L));
            verify(descriptionLinkRepository, never()).deleteByIdAndUserId(any(), any());
        }
    }

    /** {@code suggestMerchants} (PF-982) reads the user's merchants once and ranks them per name, best fit first, dropping merchants with nothing in common. */
    @Nested
    @DisplayName("suggestMerchants")
    class SuggestMerchantsTests {
        @Test
        @DisplayName("should rank per name in request order, cap at the limit and omit unrelated merchants")
        void suggestMerchants_ranksPerName() {
            // arrange
            Merchant kroger = Merchant.builder().id(1L).name(KROGER).build();
            Merchant fuel = Merchant.builder().id(2L).name("Kroger Fuel Center").build();
            Merchant publix = Merchant.builder().id(3L).name("Publix").build();
            when(merchantRepository.findAllByUserId(USER_ID)).thenReturn(List.of(publix, fuel, kroger));

            // act
            List<MerchantSuggestionDto> result = merchantService.suggestMerchants(USER_ID, List.of("KROGER FUEL CTR", "KROGER", "SHELL"), 1);

            // assert & verify
            assertEquals(List.of("KROGER FUEL CTR", "KROGER", "SHELL"), result.stream().map(MerchantSuggestionDto::name).toList());
            assertEquals(List.of(2L), result.get(0).merchants().stream().map(MerchantDto::id).toList());
            assertEquals(List.of(1L), result.get(1).merchants().stream().map(MerchantDto::id).toList());
            assertTrue(result.get(2).merchants().isEmpty());
            verify(merchantRepository, times(1)).findAllByUserId(USER_ID);
        }

        @Test
        @DisplayName("should leave out merchants that share only an abbreviation-like word")
        void suggestMerchants_dropsWeakMatches() {
            // arrange
            Merchant kroger = Merchant.builder().id(1L).name(KROGER).build();
            Merchant city = Merchant.builder().id(2L).name("City of Centerville").build();
            when(merchantRepository.findAllByUserId(USER_ID)).thenReturn(List.of(city, kroger));

            // act
            List<MerchantSuggestionDto> result = merchantService.suggestMerchants(USER_ID, List.of("KROGER FUEL CTR"), 5);

            // assert & verify
            assertEquals(List.of(1L), result.get(0).merchants().stream().map(MerchantDto::id).toList());
        }

        @Test
        @DisplayName("should break score ties by name and skip the merchant read for no names")
        void suggestMerchants_tiesByName() {
            // arrange
            Merchant zeta = Merchant.builder().id(1L).name("Shell Zeta").build();
            Merchant alpha = Merchant.builder().id(2L).name("Shell Alpha").build();
            when(merchantRepository.findAllByUserId(USER_ID)).thenReturn(List.of(zeta, alpha));

            // act
            List<MerchantSuggestionDto> result = merchantService.suggestMerchants(USER_ID, List.of("SHELL"), 5);
            List<MerchantSuggestionDto> none = merchantService.suggestMerchants(USER_ID, List.of(), 5);

            // assert & verify
            assertEquals(List.of("Shell Alpha", "Shell Zeta"), result.get(0).merchants().stream().map(MerchantDto::name).toList());
            assertTrue(none.isEmpty());
            verify(merchantRepository, times(1)).findAllByUserId(USER_ID);
        }
    }

    /** {@code findMatchingMerchants} (PF-898) resolves linked descriptions to merchants and leaves unlinked ones out. */
    @Nested
    @DisplayName("findMatchingMerchants")
    class FindMatchingMerchantsTests {
        @Test
        @DisplayName("should map linked descriptions to merchants and omit unlinked ones")
        void findMatchingMerchants_mapsLinkedOnly() {
            // arrange
            Merchant merchant = Merchant.builder().id(5L).name("Coffee").build();
            when(descriptionLinkRepository.findMerchantIdsByNormalizedDescriptions(eq(USER_ID), anyList())).thenReturn(Map.of("coffee", 5L));
            when(merchantRepository.findByIdsAndUserId(Set.of(5L), USER_ID)).thenReturn(List.of(merchant));

            // act
            Map<String, Merchant> result = merchantService.findMatchingMerchants(USER_ID, List.of(COFFEE, "OTHER"));

            // assert & verify
            assertEquals(Map.of(COFFEE, merchant), result);
            assertTrue(merchantService.findMatchingMerchants(USER_ID, List.of()).isEmpty());
        }

        @Test
        @DisplayName("should load every linked merchant in one query, not one per merchant")
        void findMatchingMerchants_loadsMerchantsOnce() {
            // arrange
            Merchant coffee = Merchant.builder().id(5L).name("Coffee").build();
            Merchant tea = Merchant.builder().id(6L).name("Tea").build();
            when(descriptionLinkRepository.findMerchantIdsByNormalizedDescriptions(eq(USER_ID), anyList()))
                    .thenReturn(Map.of("coffee", 5L, "tea", 6L, "coffee 2", 5L));
            when(merchantRepository.findByIdsAndUserId(Set.of(5L, 6L), USER_ID)).thenReturn(List.of(coffee, tea));

            // act
            Map<String, Merchant> result = merchantService.findMatchingMerchants(USER_ID, List.of(COFFEE, "TEA", "COFFEE 2"));

            // assert & verify
            assertEquals(Map.of(COFFEE, coffee, "TEA", tea, "COFFEE 2", coffee), result);
            verify(merchantRepository, never()).findByIdAndUserId(anyLong(), anyLong());
        }
    }

    /** {@code requireOwnedMerchants} (PF-898) checks every distinct merchant id against the user's own merchants and throws {@link ResourceNotFoundException} for one that isn't theirs; null and empty inputs are fine. */
    @Nested
    @DisplayName("requireOwnedMerchants")
    class RequireOwnedMerchantsTests {
        @Test
        @DisplayName("should pass when every merchant is owned, and ignore null/empty")
        void shouldPassWhenOwned() {
            // arrange
            when(merchantRepository.findByIdAndUserId(5L, USER_ID)).thenReturn(Optional.of(Merchant.builder().id(5L).build()));

            // act
            merchantService.requireOwnedMerchants(USER_ID, Arrays.asList(5L, 5L, null));
            merchantService.requireOwnedMerchants(USER_ID, null);

            // assert & verify
            verify(merchantRepository, times(1)).findByIdAndUserId(5L, USER_ID);
        }

        @Test
        @DisplayName("should throw when a merchant is not owned by the user")
        void shouldThrowWhenNotOwned() {
            // arrange
            when(merchantRepository.findByIdAndUserId(9L, USER_ID)).thenReturn(Optional.empty());

            // act & assert & verify
            assertThrows(ResourceNotFoundException.class, () -> merchantService.requireOwnedMerchants(USER_ID, List.of(9L)));
        }
    }

    /** {@code requireOwnedMerchant} (PF-905) returns the user's merchant or throws {@link ResourceNotFoundException}. */
    @Nested
    @DisplayName("requireOwnedMerchant")
    class RequireOwnedMerchantTests {
        @Test
        @DisplayName("should return the merchant when it is owned")
        void shouldReturnWhenOwned() {
            // arrange
            Merchant merchant = Merchant.builder().id(5L).name(KROGER).build();
            when(merchantRepository.findByIdAndUserId(5L, USER_ID)).thenReturn(Optional.of(merchant));

            // act
            Merchant result = merchantService.requireOwnedMerchant(USER_ID, 5L);

            // assert & verify
            org.assertj.core.api.Assertions.assertThat(result).isSameAs(merchant);
        }

        @Test
        @DisplayName("should throw when the merchant is not owned")
        void shouldThrowWhenNotOwned() {
            // arrange
            when(merchantRepository.findByIdAndUserId(9L, USER_ID)).thenReturn(Optional.empty());

            // act & assert & verify
            assertThrows(ResourceNotFoundException.class, () -> merchantService.requireOwnedMerchant(USER_ID, 9L));
        }
    }
}
