package com.mayureshpatel.pfdataservice.controller;

import com.mayureshpatel.pfdataservice.domain.merchant.MerchantListFilter;
import com.mayureshpatel.pfdataservice.dto.merchant.DescriptionLinkCheckDto;
import com.mayureshpatel.pfdataservice.dto.merchant.DescriptionLinkCheckRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.LookAlikeWarningDto;
import com.mayureshpatel.pfdataservice.dto.merchant.DescriptionLinkChangeDto;
import com.mayureshpatel.pfdataservice.dto.merchant.DescriptionLinkResultDto;
import com.mayureshpatel.pfdataservice.dto.merchant.DescriptionLinkUndoResultDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantCreateRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantDescriptionLinkBulkCreateRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantDescriptionLinkCreateRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantDescriptionLinkDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantSuggestionDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantSuggestionRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantUpdateRequest;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.security.WithCustomMockUser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;

import java.util.List;
import java.util.stream.IntStream;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("MerchantController Unit Tests")
@WithCustomMockUser()
class MerchantControllerTest extends BaseControllerTest {

    private static final String KROGER_INC = "KROGER, INC";
    private static final Long MERCHANT_ID = 101L;
    private static final Long LINK_ID = 201L;
    private static final String BASE_URL = "/api/v1/merchants";
    private static final String DESCRIPTION_LINKS_URL = "/api/v1/merchants/{id}/description-links";
    private static final String DESCRIPTION_STARBUCKS = "STARBUCKS #1";

    private static DescriptionLinkResultDto linkResult() {
        return new DescriptionLinkResultDto(MERCHANT_ID, 1, 1, 2,
                List.of(new DescriptionLinkChangeDto("starbucks #1", 55L)), List.of(9L, 10L));
    }

    @Nested
    @DisplayName("getMerchants")
    class GetMerchantsTests {

        @Test
        @DisplayName("GET should return a page of the authenticated user's merchants")
        void getMerchants_shouldReturnPage() throws Exception {
            MerchantDto dto = MerchantDto.builder().id(MERCHANT_ID).userId(USER_ID).name("Starbucks").linkCount(3)
                    .ruleCount(2).transactionCount(17).similarNames(List.of("Starbucks Reserve")).build();
            Page<MerchantDto> page = new PageImpl<>(List.of(dto), PageRequest.of(0, 20), 1);
            when(merchantService.getAllMerchants(eq(USER_ID), eq(null), eq(null), any(Pageable.class))).thenReturn(page);

            mockMvc.perform(get(BASE_URL))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.content", hasSize(1)))
                    .andExpect(jsonPath("$.content[0].id").value(MERCHANT_ID))
                    .andExpect(jsonPath("$.content[0].name").value("Starbucks"))
                    .andExpect(jsonPath("$.content[0].linkCount").value(3))
                    .andExpect(jsonPath("$.content[0].ruleCount").value(2))
                    .andExpect(jsonPath("$.content[0].transactionCount").value(17))
                    .andExpect(jsonPath("$.content[0].similarNames[0]").value("Starbucks Reserve"));

            verify(merchantService).getAllMerchants(eq(USER_ID), eq(null), eq(null), any(Pageable.class));
        }

        @Test
        @DisplayName("PF-320: GET should pass a search query param through to the service")
        void getMerchants_shouldPassThroughSearch() throws Exception {
            Page<MerchantDto> page = new PageImpl<>(List.of(), PageRequest.of(0, 20), 0);
            when(merchantService.getAllMerchants(eq(USER_ID), anyString(), eq(null), any(Pageable.class))).thenReturn(page);

            mockMvc.perform(get(BASE_URL).param("search", "starbucks"))
                    .andExpect(status().isOk());

            verify(merchantService).getAllMerchants(eq(USER_ID), eq("starbucks"), eq(null), any(Pageable.class));
        }

        @Test
        @DisplayName("PF-986: GET should pass a filter query param through to the service as its enum")
        void getMerchants_shouldPassThroughFilter() throws Exception {
            Page<MerchantDto> page = new PageImpl<>(List.of(), PageRequest.of(0, 20), 0);
            when(merchantService.getAllMerchants(eq(USER_ID), eq(null), eq(MerchantListFilter.SIMILAR_NAMES), any(Pageable.class)))
                    .thenReturn(page);

            mockMvc.perform(get(BASE_URL).param("filter", "SIMILAR_NAMES"))
                    .andExpect(status().isOk());

            verify(merchantService).getAllMerchants(eq(USER_ID), eq(null), eq(MerchantListFilter.SIMILAR_NAMES), any(Pageable.class));
        }

        @Test
        @DisplayName("PF-986: GET should reject an unknown filter with a 400 and never call the service")
        void getMerchants_shouldRejectUnknownFilter() throws Exception {
            mockMvc.perform(get(BASE_URL).param("filter", "everything"))
                    .andExpect(status().isBadRequest());

            verify(merchantService, never()).getAllMerchants(any(), any(), any(), any());
        }
    }

    @Nested
    @DisplayName("suggestMerchants")
    class SuggestMerchantsTests {

        private static final String URL = BASE_URL + "/suggestions";

        @Test
        @DisplayName("POST should return suggestions per name, defaulting the limit to 5")
        void suggestMerchants_shouldReturnSuggestions() throws Exception {
            MerchantDto kroger = new MerchantDto(MERCHANT_ID, USER_ID, "Kroger", null, null, null, null, 0, 0, 0, List.of());
            when(merchantService.suggestMerchants(USER_ID, List.of(KROGER_INC), 5))
                    .thenReturn(List.of(new MerchantSuggestionDto(KROGER_INC, List.of(kroger))));

            mockMvc.perform(post(URL)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new MerchantSuggestionRequest(List.of(KROGER_INC), null))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].name").value(KROGER_INC))
                    .andExpect(jsonPath("$[0].merchants[0].id").value(MERCHANT_ID));
            verify(merchantService).suggestMerchants(USER_ID, List.of(KROGER_INC), 5);
        }

        @Test
        @DisplayName("POST should return 400 for a limit over 20 or more than 100 names")
        void suggestMerchants_shouldValidate() throws Exception {
            List<String> tooMany = IntStream.range(0, 101).mapToObj(i -> "N" + i).toList();

            mockMvc.perform(post(URL)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new MerchantSuggestionRequest(List.of("A"), 21))))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(post(URL)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new MerchantSuggestionRequest(tooMany, 5))))
                    .andExpect(status().isBadRequest());
            verify(merchantService, never()).suggestMerchants(anyLong(), anyList(), anyInt());
        }

        @Test
        @DisplayName("POST should return 400 for a null name or a name over 255 characters")
        void suggestMerchants_shouldValidateEachName() throws Exception {
            String nullName = "{\"names\":[\"KROGER\",null],\"limit\":5}";
            String longName = objectMapper.writeValueAsString(new MerchantSuggestionRequest(List.of("K".repeat(256)), 5));

            mockMvc.perform(post(URL)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(nullName))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(post(URL)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(longName))
                    .andExpect(status().isBadRequest());
            verify(merchantService, never()).suggestMerchants(anyLong(), anyList(), anyInt());
        }
    }

    @Nested
    @DisplayName("createMerchant")
    class CreateMerchantTests {

        @Test
        @DisplayName("POST should create the merchant and return the new id")
        void createMerchant_shouldCreate() throws Exception {
            MerchantCreateRequest request = MerchantCreateRequest.builder().userId(USER_ID).name("Trader Joe's").build();
            when(merchantService.createMerchant(eq(USER_ID), any(MerchantCreateRequest.class))).thenReturn(42L);

            mockMvc.perform(post(BASE_URL)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(content().string("42"));

            verify(merchantService).createMerchant(eq(USER_ID), any(MerchantCreateRequest.class));
        }

        @Test
        @DisplayName("POST should return 400 Bad Request when name is blank")
        void createMerchant_shouldReturn400WhenNameBlank() throws Exception {
            MerchantCreateRequest request = MerchantCreateRequest.builder().userId(USER_ID).name("").build();

            mockMvc.perform(post(BASE_URL)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.validationErrors[0].field").value("name"));
        }
    }

    @Nested
    @DisplayName("updateMerchant")
    class UpdateMerchantTests {

        @Test
        @DisplayName("PUT should update the merchant and return the rows-affected count")
        void updateMerchant_shouldUpdate() throws Exception {
            MerchantUpdateRequest request = MerchantUpdateRequest.builder().id(MERCHANT_ID).name("Corrected Name").build();
            when(merchantService.updateMerchant(eq(USER_ID), any(MerchantUpdateRequest.class))).thenReturn(1);

            mockMvc.perform(put(BASE_URL)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(content().string("1"));

            verify(merchantService).updateMerchant(eq(USER_ID), any(MerchantUpdateRequest.class));
        }

        @Test
        @DisplayName("PUT should return 400 Bad Request when name is blank")
        void updateMerchant_shouldReturn400WhenNameBlank() throws Exception {
            MerchantUpdateRequest request = MerchantUpdateRequest.builder().id(MERCHANT_ID).name("").build();

            mockMvc.perform(put(BASE_URL)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.validationErrors[0].field").value("name"));
        }

        @Test
        @DisplayName("PUT should return 404 Not Found when the merchant doesn't exist")
        void updateMerchant_shouldReturn404WhenNotFound() throws Exception {
            MerchantUpdateRequest request = MerchantUpdateRequest.builder().id(MERCHANT_ID).name("Corrected Name").build();
            when(merchantService.updateMerchant(eq(USER_ID), any(MerchantUpdateRequest.class)))
                    .thenThrow(new ResourceNotFoundException("Merchant not found."));

            mockMvc.perform(put(BASE_URL)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("Merchant not found."));
        }

        @Test
        @DisplayName("PUT should return 403 Forbidden when the authenticated user does not own the merchant "
                + "-- exercises the real @PreAuthorize + SecurityService.isMerchantOwner path, not a "
                + "service-level exception standing in for it")
        void updateMerchant_shouldReturn403WhenNotOwner() throws Exception {
            when(securityService.isMerchantOwner(eq(MERCHANT_ID), any())).thenReturn(false);
            MerchantUpdateRequest request = MerchantUpdateRequest.builder().id(MERCHANT_ID).name("Someone Else's Merchant").build();

            mockMvc.perform(put(BASE_URL)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isForbidden());

            verify(merchantService, never()).updateMerchant(anyLong(), any());
        }
    }

    @Nested
    @DisplayName("deleteMerchant")
    class DeleteMerchantTests {

        @Test
        @DisplayName("DELETE should delete the merchant and return 204")
        void deleteMerchant_shouldDelete() throws Exception {
            mockMvc.perform(delete("/api/v1/merchants/{id}", MERCHANT_ID).with(csrf()))
                    .andExpect(status().isNoContent());

            verify(merchantService).deleteMerchant(USER_ID, MERCHANT_ID);
        }

        @Test
        @DisplayName("DELETE should return 403 Forbidden when the authenticated user does not own the merchant")
        void deleteMerchant_shouldReturn403WhenNotOwner() throws Exception {
            when(securityService.isMerchantOwner(eq(MERCHANT_ID), any())).thenReturn(false);

            mockMvc.perform(delete("/api/v1/merchants/{id}", MERCHANT_ID).with(csrf()))
                    .andExpect(status().isForbidden());

            verify(merchantService, never()).deleteMerchant(anyLong(), anyLong());
        }
    }

    @Nested
    @DisplayName("getDescriptionLinks")
    class GetDescriptionLinksTests {

        @Test
        @DisplayName("GET /{id}/description-links should return the merchant's linked descriptions")
        void getDescriptionLinks_shouldReturnLinks() throws Exception {
            MerchantDescriptionLinkDto link = MerchantDescriptionLinkDto.builder()
                    .id(LINK_ID).merchantId(MERCHANT_ID).description(DESCRIPTION_STARBUCKS).build();
            when(merchantService.getDescriptionLinks(USER_ID, MERCHANT_ID)).thenReturn(List.of(link));

            mockMvc.perform(get(DESCRIPTION_LINKS_URL, MERCHANT_ID))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].description").value(DESCRIPTION_STARBUCKS));

            verify(merchantService).getDescriptionLinks(USER_ID, MERCHANT_ID);
        }

        @Test
        @DisplayName("GET /{id}/description-links should return 403 Forbidden when not owner")
        void getDescriptionLinks_shouldReturn403WhenNotOwner() throws Exception {
            when(securityService.isMerchantOwner(eq(MERCHANT_ID), any())).thenReturn(false);

            mockMvc.perform(get(DESCRIPTION_LINKS_URL, MERCHANT_ID))
                    .andExpect(status().isForbidden());
        }
    }

    @Nested
    @DisplayName("addDescriptionLink")
    class AddDescriptionLinkTests {

        @Test
        @DisplayName("POST /{id}/description-links should link, fill and return 200 with the result")
        void addDescriptionLink_shouldRecord() throws Exception {
            MerchantDescriptionLinkCreateRequest request = new MerchantDescriptionLinkCreateRequest(DESCRIPTION_STARBUCKS);
            when(descriptionLinkService.linkDescriptions(USER_ID, MERCHANT_ID, List.of(DESCRIPTION_STARBUCKS))).thenReturn(linkResult());

            mockMvc.perform(post(DESCRIPTION_LINKS_URL, MERCHANT_ID)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.merchantId").value(MERCHANT_ID))
                    .andExpect(jsonPath("$.movedCount").value(1))
                    .andExpect(jsonPath("$.transactionsFilled").value(2))
                    .andExpect(jsonPath("$.linkChanges[0].previousMerchantId").value(55))
                    .andExpect(jsonPath("$.filledTransactionIds", hasSize(2)));

            verify(descriptionLinkService).linkDescriptions(USER_ID, MERCHANT_ID, List.of(DESCRIPTION_STARBUCKS));
        }

        @Test
        @DisplayName("POST /{id}/description-links should return 400 Bad Request when description is blank")
        void addDescriptionLink_shouldReturn400WhenBlank() throws Exception {
            MerchantDescriptionLinkCreateRequest request = new MerchantDescriptionLinkCreateRequest("");

            mockMvc.perform(post(DESCRIPTION_LINKS_URL, MERCHANT_ID)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest());

            verify(descriptionLinkService, never()).linkDescriptions(anyLong(), anyLong(), anyList());
        }

        @Test
        @DisplayName("POST /{id}/description-links should return 403 Forbidden when not owner")
        void addDescriptionLink_shouldReturn403WhenNotOwner() throws Exception {
            when(securityService.isMerchantOwner(eq(MERCHANT_ID), any())).thenReturn(false);
            MerchantDescriptionLinkCreateRequest request = new MerchantDescriptionLinkCreateRequest(DESCRIPTION_STARBUCKS);

            mockMvc.perform(post(DESCRIPTION_LINKS_URL, MERCHANT_ID)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isForbidden());

            verify(descriptionLinkService, never()).linkDescriptions(anyLong(), anyLong(), anyList());
        }
    }

    @Nested
    @DisplayName("addDescriptionLinks")
    class AddDescriptionLinksTests {

        private static final String BULK_URL = DESCRIPTION_LINKS_URL + "/bulk";

        @Test
        @DisplayName("POST /{id}/description-links/bulk should link every description and return 200 with the result")
        void addDescriptionLinks_shouldRecord() throws Exception {
            MerchantDescriptionLinkBulkCreateRequest request = new MerchantDescriptionLinkBulkCreateRequest(List.of(DESCRIPTION_STARBUCKS, "SHELL OIL"));
            when(descriptionLinkService.linkDescriptions(USER_ID, MERCHANT_ID, List.of(DESCRIPTION_STARBUCKS, "SHELL OIL"))).thenReturn(linkResult());

            mockMvc.perform(post(BULK_URL, MERCHANT_ID)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.linkedCount").value(1));

            verify(descriptionLinkService).linkDescriptions(USER_ID, MERCHANT_ID, List.of(DESCRIPTION_STARBUCKS, "SHELL OIL"));
        }

        @Test
        @DisplayName("POST /{id}/description-links/bulk should return 400 Bad Request for an empty list")
        void addDescriptionLinks_shouldReturn400WhenEmpty() throws Exception {
            MerchantDescriptionLinkBulkCreateRequest request = new MerchantDescriptionLinkBulkCreateRequest(List.of());

            mockMvc.perform(post(BULK_URL, MERCHANT_ID)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest());

            verify(descriptionLinkService, never()).linkDescriptions(anyLong(), anyLong(), anyList());
        }

        @Test
        @DisplayName("POST /{id}/description-links/bulk should return 400 Bad Request when an entry is blank")
        void addDescriptionLinks_shouldReturn400WhenEntryBlank() throws Exception {
            MerchantDescriptionLinkBulkCreateRequest request = new MerchantDescriptionLinkBulkCreateRequest(List.of(DESCRIPTION_STARBUCKS, " "));

            mockMvc.perform(post(BULK_URL, MERCHANT_ID)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest());

            verify(descriptionLinkService, never()).linkDescriptions(anyLong(), anyLong(), anyList());
        }

        @Test
        @DisplayName("POST /{id}/description-links/bulk should return 403 Forbidden when not owner")
        void addDescriptionLinks_shouldReturn403WhenNotOwner() throws Exception {
            when(securityService.isMerchantOwner(eq(MERCHANT_ID), any())).thenReturn(false);
            MerchantDescriptionLinkBulkCreateRequest request = new MerchantDescriptionLinkBulkCreateRequest(List.of(DESCRIPTION_STARBUCKS));

            mockMvc.perform(post(BULK_URL, MERCHANT_ID)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isForbidden());

            verify(descriptionLinkService, never()).linkDescriptions(anyLong(), anyLong(), anyList());
        }
    }

    @Nested
    @DisplayName("checkDescriptionLinks")
    class CheckDescriptionLinksTests {

        private static final String CHECK_URL = DESCRIPTION_LINKS_URL + "/check";
        private static final String STORE = "KROGER #1";
        private static final String FUEL = "KROGER FUEL CTR #1";

        @Test
        @DisplayName("POST /{id}/description-links/check should return the warnings")
        void checkDescriptionLinks_shouldReturnWarnings() throws Exception {
            MerchantDto fuel = new MerchantDto(2L, USER_ID, "Kroger Fuel Center", null, null, null, null, 0, 0, 0, List.of());
            LookAlikeWarningDto warning = new LookAlikeWarningDto(
                    "KROGER FUEL CTR", List.of("FUEL", "CTR"), List.of(), List.of(FUEL), List.of(fuel), "KROGER");
            when(descriptionLinkService.checkDescriptionLinks(USER_ID, MERCHANT_ID, List.of(STORE, FUEL)))
                    .thenReturn(new DescriptionLinkCheckDto(MERCHANT_ID, List.of(warning)));

            mockMvc.perform(post(CHECK_URL, MERCHANT_ID)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(
                                    new DescriptionLinkCheckRequest(List.of(STORE, FUEL)))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.merchantId").value(MERCHANT_ID))
                    .andExpect(jsonPath("$.warnings[0].words[0]").value("FUEL"))
                    .andExpect(jsonPath("$.warnings[0].merchants[0].name").value("Kroger Fuel Center"))
                    .andExpect(jsonPath("$.warnings[0].nextToGroup").value("KROGER"));
            verify(descriptionLinkService).checkDescriptionLinks(USER_ID, MERCHANT_ID, List.of(STORE, FUEL));
        }

        @Test
        @DisplayName("POST /{id}/description-links/check should return 400 for no descriptions or more than 5000")
        void checkDescriptionLinks_shouldValidate() throws Exception {
            List<String> tooMany = IntStream.range(0, 5001).mapToObj(i -> "D" + i).toList();

            mockMvc.perform(post(CHECK_URL, MERCHANT_ID)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new DescriptionLinkCheckRequest(List.of()))))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(post(CHECK_URL, MERCHANT_ID)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new DescriptionLinkCheckRequest(tooMany))))
                    .andExpect(status().isBadRequest());
            verify(descriptionLinkService, never()).checkDescriptionLinks(anyLong(), anyLong(), anyList());
        }

        @Test
        @DisplayName("POST /{id}/description-links/check should return 403 Forbidden when not owner")
        void checkDescriptionLinks_shouldReturn403WhenNotOwner() throws Exception {
            when(securityService.isMerchantOwner(eq(MERCHANT_ID), any())).thenReturn(false);

            mockMvc.perform(post(CHECK_URL, MERCHANT_ID)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new DescriptionLinkCheckRequest(List.of(STORE)))))
                    .andExpect(status().isForbidden());
            verify(descriptionLinkService, never()).checkDescriptionLinks(anyLong(), anyLong(), anyList());
        }
    }

    @Nested
    @DisplayName("undoDescriptionLinks")
    class UndoDescriptionLinksTests {

        private static final String UNDO_URL = DESCRIPTION_LINKS_URL + "/undo";

        @Test
        @DisplayName("POST /{id}/description-links/undo should undo and return 200 with the undo result")
        void undo_shouldReturnResult() throws Exception {
            DescriptionLinkResultDto result = linkResult();
            when(descriptionLinkService.undoLink(USER_ID, result)).thenReturn(new DescriptionLinkUndoResultDto(1, 0, 1, List.of(10L)));

            mockMvc.perform(post(UNDO_URL, MERCHANT_ID)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(result)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.linksRestored").value(1))
                    .andExpect(jsonPath("$.transactionsRestored").value(1))
                    .andExpect(jsonPath("$.skippedTransactionIds[0]").value(10));

            verify(descriptionLinkService).undoLink(USER_ID, result);
        }

        @Test
        @DisplayName("POST /{id}/description-links/undo should return 400 when the result is for another merchant")
        void undo_shouldReturn400ForOtherMerchant() throws Exception {
            DescriptionLinkResultDto result = new DescriptionLinkResultDto(999L, 0, 0, 0, List.of(), List.of());

            mockMvc.perform(post(UNDO_URL, MERCHANT_ID)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(result)))
                    .andExpect(status().isBadRequest());

            verify(descriptionLinkService, never()).undoLink(anyLong(), any());
        }

        @Test
        @DisplayName("POST /{id}/description-links/undo should return 400 when the lists are missing")
        void undo_shouldReturn400WhenMalformed() throws Exception {
            String body = "{\"merchantId\":" + MERCHANT_ID + "}";

            mockMvc.perform(post(UNDO_URL, MERCHANT_ID)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());

            verify(descriptionLinkService, never()).undoLink(anyLong(), any());
        }

        @Test
        @DisplayName("POST /{id}/description-links/undo should return 403 Forbidden when not owner")
        void undo_shouldReturn403WhenNotOwner() throws Exception {
            when(securityService.isMerchantOwner(eq(MERCHANT_ID), any())).thenReturn(false);

            mockMvc.perform(post(UNDO_URL, MERCHANT_ID)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(linkResult())))
                    .andExpect(status().isForbidden());

            verify(descriptionLinkService, never()).undoLink(anyLong(), any());
        }
    }

    @Nested
    @DisplayName("deleteDescriptionLink")
    class DeleteDescriptionLinkTests {

        @Test
        @DisplayName("DELETE /{id}/description-links/{linkId} should delete the link and return 204")
        void deleteDescriptionLink_shouldDelete() throws Exception {
            mockMvc.perform(delete("/api/v1/merchants/{id}/description-links/{linkId}", MERCHANT_ID, LINK_ID).with(csrf()))
                    .andExpect(status().isNoContent());

            verify(merchantService).deleteDescriptionLink(USER_ID, LINK_ID);
        }

        @Test
        @DisplayName("DELETE /{id}/description-links/{linkId} should return 403 Forbidden when not owner")
        void deleteDescriptionLink_shouldReturn403WhenNotOwner() throws Exception {
            when(securityService.isMerchantOwner(eq(MERCHANT_ID), any())).thenReturn(false);

            mockMvc.perform(delete("/api/v1/merchants/{id}/description-links/{linkId}", MERCHANT_ID, LINK_ID).with(csrf()))
                    .andExpect(status().isForbidden());

            verify(merchantService, never()).deleteDescriptionLink(anyLong(), anyLong());
        }
    }
}
