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

    @Nested
    @DisplayName("getAllMerchants")
    class GetAllMerchantsTests {

        @Test
        @DisplayName("should map every repository result to a MerchantDto")
        void shouldMapRepositoryResultsToDtos() {
            Merchant merchant = Merchant.builder().id(1L).userId(USER_ID).name("Target")
                    .linkCount(2).ruleCount(1).transactionCount(40).similarNames(List.of("Target Optical")).build();
            Pageable pageable = PageRequest.of(0, 20);
            when(merchantRepository.findAllByUserId(USER_ID, null, null, pageable))
                    .thenReturn(new PageImpl<>(List.of(merchant), pageable, 1));

            Page<MerchantDto> result = merchantService.getAllMerchants(USER_ID, null, null, pageable);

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
            Pageable pageable = PageRequest.of(0, 20);
            when(merchantRepository.findAllByUserId(USER_ID, "target", MerchantListFilter.NO_RULES, pageable))
                    .thenReturn(new PageImpl<>(List.of(), pageable, 0));

            merchantService.getAllMerchants(USER_ID, "target", MerchantListFilter.NO_RULES, pageable);

            verify(merchantRepository).findAllByUserId(USER_ID, "target", MerchantListFilter.NO_RULES, pageable);
        }
    }

    @Nested
    @DisplayName("createMerchant")
    class CreateMerchantTests {

        @Test
        @DisplayName("should insert with the given name/location and return the new id")
        void shouldInsertAndReturnId() {
            MerchantCreateRequest request = MerchantCreateRequest.builder()
                    .userId(USER_ID).name("Trader Joe's").city("Atlanta").build();
            when(merchantRepository.insert(any(MerchantCreateRequest.class))).thenReturn(42L);

            Long result = merchantService.createMerchant(USER_ID, request);

            assertEquals(42L, result);
        }

        @Test
        @DisplayName("should always insert with userId from the authenticated caller, not whatever the request carries")
        void shouldOverrideUserIdFromCaller() {
            MerchantCreateRequest request = MerchantCreateRequest.builder()
                    .userId(999L).name("Trader Joe's").build();
            when(merchantRepository.insert(any(MerchantCreateRequest.class))).thenReturn(42L);

            merchantService.createMerchant(USER_ID, request);

            ArgumentCaptor<MerchantCreateRequest> captor = ArgumentCaptor.forClass(MerchantCreateRequest.class);
            verify(merchantRepository).insert(captor.capture());
            assertEquals(USER_ID, captor.getValue().getUserId());
            assertEquals("Trader Joe's", captor.getValue().getName());
        }
    }

    @Nested
    @DisplayName("updateMerchant")
    class UpdateMerchantTests {

        @Test
        @DisplayName("should update an owned merchant and return the affected row count")
        void shouldUpdateOwnedMerchant() {
            MerchantUpdateRequest request = MerchantUpdateRequest.builder().id(7L).name("Corrected Name").build();
            Merchant owned = Merchant.builder().id(7L).userId(USER_ID).name("Starbucks").build();
            when(merchantRepository.findByIdAndUserId(7L, USER_ID)).thenReturn(Optional.of(owned));
            when(merchantRepository.update(request, USER_ID)).thenReturn(1);

            int result = merchantService.updateMerchant(USER_ID, request);

            assertEquals(1, result);
            verify(merchantRepository).update(request, USER_ID);
        }

        @Test
        @DisplayName("should throw, and never call update(), for a merchant not owned by the requesting user "
                + "-- defense-in-depth even if @PreAuthorize is somehow bypassed")
        void shouldThrowForUnownedMerchant() {
            MerchantUpdateRequest request = MerchantUpdateRequest.builder().id(7L).name("Corrected Name").build();
            when(merchantRepository.findByIdAndUserId(7L, USER_ID)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class, () -> merchantService.updateMerchant(USER_ID, request));
            verify(merchantRepository, never()).update(any(), any());
        }
    }

    @Nested
    @DisplayName("deleteMerchant")
    class DeleteMerchantTests {

        @Test
        @DisplayName("should delete an owned merchant")
        void shouldDeleteOwnedMerchant() {
            Merchant owned = Merchant.builder().id(7L).userId(USER_ID).name("Starbucks").build();
            when(merchantRepository.findByIdAndUserId(7L, USER_ID)).thenReturn(Optional.of(owned));

            merchantService.deleteMerchant(USER_ID, 7L);

            verify(merchantRepository).delete(7L, USER_ID);
        }

        @Test
        @DisplayName("PF-884: should refuse, with a clear message, while an active recurring item uses the merchant")
        void shouldRefuseWhileUsedByRecurringItem() {
            Merchant owned = Merchant.builder().id(7L).userId(USER_ID).name("Netflix").build();
            when(merchantRepository.findByIdAndUserId(7L, USER_ID)).thenReturn(Optional.of(owned));
            when(recurringRepository.countActiveByMerchantId(7L, USER_ID)).thenReturn(1L);

            IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> merchantService.deleteMerchant(USER_ID, 7L));

            assertTrue(thrown.getMessage().contains("recurring"));
            verify(merchantRepository, never()).delete(any(), any());
        }

        @Test
        @DisplayName("PF-884: should purge the merchant's already-deleted recurring rows before deleting it")
        void shouldPurgeSoftDeletedRecurringRows() {
            Merchant owned = Merchant.builder().id(7L).userId(USER_ID).name("Netflix").build();
            when(merchantRepository.findByIdAndUserId(7L, USER_ID)).thenReturn(Optional.of(owned));
            when(recurringRepository.countActiveByMerchantId(7L, USER_ID)).thenReturn(0L);

            merchantService.deleteMerchant(USER_ID, 7L);

            org.mockito.InOrder order = org.mockito.Mockito.inOrder(recurringRepository, merchantRepository);
            order.verify(recurringRepository).purgeDeletedByMerchantId(7L, USER_ID);
            order.verify(merchantRepository).delete(7L, USER_ID);
        }

        @Test
        @DisplayName("should throw, and never call delete(), for a merchant not owned by the requesting user")
        void shouldThrowForUnownedMerchant() {
            when(merchantRepository.findByIdAndUserId(7L, USER_ID)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class, () -> merchantService.deleteMerchant(USER_ID, 7L));
            verify(merchantRepository, never()).delete(any(), any());
        }
    }

    @Nested
    @DisplayName("findMatchingMerchantId")
    class FindMatchingMerchantIdTests {

        @Test
        @DisplayName("should return the linked merchant's id when a link exists")
        void shouldReturnMatchWhenLinkExists() {
            when(descriptionLinkRepository.findMerchantIdsByNormalizedDescriptions(USER_ID, List.of(NORMALIZED_STARBUCKS)))
                    .thenReturn(Map.of(NORMALIZED_STARBUCKS, 99L));

            Optional<Long> result = merchantService.findMatchingMerchantId(USER_ID, DISPLAY_STARBUCKS);

            assertEquals(Optional.of(99L), result);
        }

        @Test
        @DisplayName("PF-845: should return empty, never create anything, when no link exists")
        void shouldReturnEmptyWhenNoLinkExists() {
            when(descriptionLinkRepository.findMerchantIdsByNormalizedDescriptions(USER_ID, List.of("unknown store")))
                    .thenReturn(Map.of());

            Optional<Long> result = merchantService.findMatchingMerchantId(USER_ID, "Unknown Store");

            assertTrue(result.isEmpty());
            verify(merchantRepository, never()).insert(any(MerchantCreateRequest.class));
        }
    }

    @Nested
    @DisplayName("findMatchingMerchantIds (batch)")
    class FindMatchingMerchantIdsBatchTests {

        @Test
        @DisplayName("should resolve descriptions that have a link and never create anything")
        void shouldResolveLinkedDescriptionsOnly() {
            List<String> descriptions = List.of(DISPLAY_STARBUCKS, "TARGET #2");
            when(descriptionLinkRepository.findMerchantIdsByNormalizedDescriptions(USER_ID, List.of(NORMALIZED_STARBUCKS, "target #2")))
                    .thenReturn(Map.of(NORMALIZED_STARBUCKS, 1L, "target #2", 2L));

            Map<String, Long> result = merchantService.findMatchingMerchantIds(USER_ID, descriptions);

            assertEquals(Map.of(DISPLAY_STARBUCKS, 1L, "TARGET #2", 2L), result);
            verify(merchantRepository, never()).insert(any(MerchantCreateRequest.class));
        }

        @Test
        @DisplayName("PF-845: a description with no link is simply absent from the result, not an error")
        void shouldOmitUnlinkedDescriptions() {
            List<String> descriptions = List.of(DISPLAY_STARBUCKS, "UNKNOWN STORE");
            when(descriptionLinkRepository.findMerchantIdsByNormalizedDescriptions(USER_ID, List.of(NORMALIZED_STARBUCKS, "unknown store")))
                    .thenReturn(Map.of(NORMALIZED_STARBUCKS, 1L));

            Map<String, Long> result = merchantService.findMatchingMerchantIds(USER_ID, descriptions);

            assertEquals(Map.of(DISPLAY_STARBUCKS, 1L), result);
            assertFalse(result.containsKey("UNKNOWN STORE"));
        }

        @Test
        @DisplayName("should return an empty map and never touch the repository when given no descriptions")
        void shouldReturnEmptyMapForNoDescriptions() {
            Map<String, Long> result = merchantService.findMatchingMerchantIds(USER_ID, List.of());

            assertTrue(result.isEmpty());
            verify(descriptionLinkRepository, never()).findMerchantIdsByNormalizedDescriptions(any(), any());
        }

        @Test
        @DisplayName("PF-845: two raw descriptions that differ only by case or whitespace match the same link")
        void shouldCollapseFormattingVariantsToOneMatch() {
            List<String> descriptions = List.of("STARBUCKS #100", "starbucks   #100");
            when(descriptionLinkRepository.findMerchantIdsByNormalizedDescriptions(USER_ID, List.of("starbucks #100")))
                    .thenReturn(Map.of("starbucks #100", 9L));

            Map<String, Long> result = merchantService.findMatchingMerchantIds(USER_ID, descriptions);

            assertEquals(9L, result.get("STARBUCKS #100"));
            assertEquals(9L, result.get("starbucks   #100"));
        }
    }

    @Nested
    @DisplayName("recordDescriptionLink")
    class RecordDescriptionLinkTests {

        @Test
        @DisplayName("should upsert with the light-normalized description as the lookup key")
        void shouldUpsertWithNormalizedKey() {
            merchantService.recordDescriptionLink(USER_ID, 7L, RAW_STARBUCKS_PADDED);

            verify(descriptionLinkRepository).upsert(USER_ID, 7L, RAW_STARBUCKS_PADDED, NORMALIZED_STARBUCKS);
        }
    }

    @Nested
    @DisplayName("getDescriptionLinks")
    class GetDescriptionLinksTests {

        @Test
        @DisplayName("should map every linked description to a DTO for an owned merchant")
        void shouldReturnLinksAsDtos() {
            Merchant owned = Merchant.builder().id(7L).userId(USER_ID).name("Starbucks").build();
            when(merchantRepository.findByIdAndUserId(7L, USER_ID)).thenReturn(Optional.of(owned));
            MerchantDescriptionLink link = MerchantDescriptionLink.builder()
                    .id(1L).userId(USER_ID).merchantId(7L).description(DISPLAY_STARBUCKS).build();
            when(descriptionLinkRepository.findByMerchantIdAndUserId(7L, USER_ID)).thenReturn(List.of(link));

            List<MerchantDescriptionLinkDto> result = merchantService.getDescriptionLinks(USER_ID, 7L);

            assertEquals(1, result.size());
            assertEquals(DISPLAY_STARBUCKS, result.get(0).description());
        }

        @Test
        @DisplayName("should throw for a merchant not owned by the requesting user")
        void shouldThrowForUnownedMerchant() {
            when(merchantRepository.findByIdAndUserId(7L, USER_ID)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class, () -> merchantService.getDescriptionLinks(USER_ID, 7L));
        }
    }

    @Nested
    @DisplayName("deleteDescriptionLink")
    class DeleteDescriptionLinkTests {

        @Test
        @DisplayName("should delete an owned link")
        void shouldDeleteOwnedLink() {
            MerchantDescriptionLink link = MerchantDescriptionLink.builder()
                    .id(1L).userId(USER_ID).merchantId(7L).description(DISPLAY_STARBUCKS).build();
            when(descriptionLinkRepository.findByIdAndUserId(1L, USER_ID)).thenReturn(Optional.of(link));

            merchantService.deleteDescriptionLink(USER_ID, 1L);

            verify(descriptionLinkRepository).deleteByIdAndUserId(1L, USER_ID);
        }

        @Test
        @DisplayName("should throw, and never call delete(), for a link not owned by the requesting user")
        void shouldThrowForUnownedLink() {
            when(descriptionLinkRepository.findByIdAndUserId(1L, USER_ID)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class, () -> merchantService.deleteDescriptionLink(USER_ID, 1L));
            verify(descriptionLinkRepository, never()).deleteByIdAndUserId(any(), any());
        }
    }

    @Nested
    @DisplayName("suggestMerchants")
    class SuggestMerchantsTests {
        @Test
        @DisplayName("should rank per name in request order, cap at the limit and omit unrelated merchants")
        void suggestMerchants_ranksPerName() {
            Merchant kroger = Merchant.builder().id(1L).name(KROGER).build();
            Merchant fuel = Merchant.builder().id(2L).name("Kroger Fuel Center").build();
            Merchant publix = Merchant.builder().id(3L).name("Publix").build();
            when(merchantRepository.findAllByUserId(USER_ID)).thenReturn(List.of(publix, fuel, kroger));

            List<MerchantSuggestionDto> result = merchantService.suggestMerchants(USER_ID, List.of("KROGER FUEL CTR", "KROGER", "SHELL"), 1);

            assertEquals(List.of("KROGER FUEL CTR", "KROGER", "SHELL"), result.stream().map(MerchantSuggestionDto::name).toList());
            assertEquals(List.of(2L), result.get(0).merchants().stream().map(MerchantDto::id).toList());
            assertEquals(List.of(1L), result.get(1).merchants().stream().map(MerchantDto::id).toList());
            assertTrue(result.get(2).merchants().isEmpty());
            verify(merchantRepository, times(1)).findAllByUserId(USER_ID);
        }

        @Test
        @DisplayName("should leave out merchants that share only an abbreviation-like word")
        void suggestMerchants_dropsWeakMatches() {
            Merchant kroger = Merchant.builder().id(1L).name(KROGER).build();
            Merchant city = Merchant.builder().id(2L).name("City of Centerville").build();
            when(merchantRepository.findAllByUserId(USER_ID)).thenReturn(List.of(city, kroger));

            List<MerchantSuggestionDto> result = merchantService.suggestMerchants(USER_ID, List.of("KROGER FUEL CTR"), 5);

            assertEquals(List.of(1L), result.get(0).merchants().stream().map(MerchantDto::id).toList());
        }

        @Test
        @DisplayName("should break score ties by name and skip the merchant read for no names")
        void suggestMerchants_tiesByName() {
            Merchant zeta = Merchant.builder().id(1L).name("Shell Zeta").build();
            Merchant alpha = Merchant.builder().id(2L).name("Shell Alpha").build();
            when(merchantRepository.findAllByUserId(USER_ID)).thenReturn(List.of(zeta, alpha));

            List<MerchantSuggestionDto> result = merchantService.suggestMerchants(USER_ID, List.of("SHELL"), 5);
            List<MerchantSuggestionDto> none = merchantService.suggestMerchants(USER_ID, List.of(), 5);

            assertEquals(List.of("Shell Alpha", "Shell Zeta"), result.get(0).merchants().stream().map(MerchantDto::name).toList());
            assertTrue(none.isEmpty());
            verify(merchantRepository, times(1)).findAllByUserId(USER_ID);
        }
    }

    @Nested
    @DisplayName("findMatchingMerchants")
    class FindMatchingMerchantsTests {
        @Test
        @DisplayName("should map linked descriptions to merchants and omit unlinked ones")
        void findMatchingMerchants_mapsLinkedOnly() {
            Merchant merchant = Merchant.builder().id(5L).name("Coffee").build();
            when(descriptionLinkRepository.findMerchantIdsByNormalizedDescriptions(eq(USER_ID), anyList())).thenReturn(Map.of("coffee", 5L));
            when(merchantRepository.findByIdsAndUserId(Set.of(5L), USER_ID)).thenReturn(List.of(merchant));

            Map<String, Merchant> result = merchantService.findMatchingMerchants(USER_ID, List.of(COFFEE, "OTHER"));

            assertEquals(Map.of(COFFEE, merchant), result);
            assertTrue(merchantService.findMatchingMerchants(USER_ID, List.of()).isEmpty());
        }

        @Test
        @DisplayName("should load every linked merchant in one query, not one per merchant")
        void findMatchingMerchants_loadsMerchantsOnce() {
            Merchant coffee = Merchant.builder().id(5L).name("Coffee").build();
            Merchant tea = Merchant.builder().id(6L).name("Tea").build();
            when(descriptionLinkRepository.findMerchantIdsByNormalizedDescriptions(eq(USER_ID), anyList()))
                    .thenReturn(Map.of("coffee", 5L, "tea", 6L, "coffee 2", 5L));
            when(merchantRepository.findByIdsAndUserId(Set.of(5L, 6L), USER_ID)).thenReturn(List.of(coffee, tea));

            Map<String, Merchant> result = merchantService.findMatchingMerchants(USER_ID, List.of(COFFEE, "TEA", "COFFEE 2"));

            assertEquals(Map.of(COFFEE, coffee, "TEA", tea, "COFFEE 2", coffee), result);
            verify(merchantRepository, never()).findByIdAndUserId(anyLong(), anyLong());
        }
    }

    @Nested
    @DisplayName("requireOwnedMerchants")
    class RequireOwnedMerchantsTests {
        @Test
        @DisplayName("should pass when every merchant is owned, and ignore null/empty")
        void shouldPassWhenOwned() {
            when(merchantRepository.findByIdAndUserId(5L, USER_ID)).thenReturn(Optional.of(Merchant.builder().id(5L).build()));

            merchantService.requireOwnedMerchants(USER_ID, Arrays.asList(5L, 5L, null));
            merchantService.requireOwnedMerchants(USER_ID, null);

            verify(merchantRepository, times(1)).findByIdAndUserId(5L, USER_ID);
        }

        @Test
        @DisplayName("should throw when a merchant is not owned by the user")
        void shouldThrowWhenNotOwned() {
            when(merchantRepository.findByIdAndUserId(9L, USER_ID)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class, () -> merchantService.requireOwnedMerchants(USER_ID, List.of(9L)));
        }
    }

    @Nested
    @DisplayName("requireOwnedMerchant")
    class RequireOwnedMerchantTests {
        @Test
        @DisplayName("should return the merchant when it is owned")
        void shouldReturnWhenOwned() {
            Merchant merchant = Merchant.builder().id(5L).name(KROGER).build();
            when(merchantRepository.findByIdAndUserId(5L, USER_ID)).thenReturn(Optional.of(merchant));

            Merchant result = merchantService.requireOwnedMerchant(USER_ID, 5L);

            org.assertj.core.api.Assertions.assertThat(result).isSameAs(merchant);
        }

        @Test
        @DisplayName("should throw when the merchant is not owned")
        void shouldThrowWhenNotOwned() {
            when(merchantRepository.findByIdAndUserId(9L, USER_ID)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class, () -> merchantService.requireOwnedMerchant(USER_ID, 9L));
        }
    }
}
