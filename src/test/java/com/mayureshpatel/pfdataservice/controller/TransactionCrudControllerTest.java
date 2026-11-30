package com.mayureshpatel.pfdataservice.controller;

import com.mayureshpatel.pfdataservice.dto.transaction.DescriptionGroupDto;
import com.mayureshpatel.pfdataservice.dto.transaction.DescriptionGroupPageDto;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionDescriptionDto;
import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionCreateRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionDto;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionUpdateRequest;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.repository.transaction.specification.TransactionSpecification.TransactionFilter;
import com.mayureshpatel.pfdataservice.security.WithCustomMockUser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.web.PagedModel;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithAnonymousUser;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Unit tests for {@link TransactionCrudController}.
 * Follows the Gold Standard for controller testing.
 */
@DisplayName("TransactionCrudController Unit Tests")
@WithCustomMockUser(id = BaseControllerTest.USER_ID)
class TransactionCrudControllerTest extends BaseControllerTest {

    private static final String BASE_URL = "/api/v1/transactions";
    private static final Long TRANSACTION_ID = 1L;

    /** {@code GET /api/v1/transactions/suggestions/transfers} delegates to {@code TransactionService#findPotentialTransfers}. */
    @Nested
    @DisplayName("getTransferSuggestions")
    class GetTransferSuggestionsTests {
        @Test
        @DisplayName("GET /suggestions/transfers should return suggestions")
        void getTransferSuggestions_shouldReturnList() throws Exception {
            when(transactionService.findPotentialTransfers(USER_ID)).thenReturn(List.of());
            mockMvc.perform(get("/api/v1/transactions/suggestions/transfers"))
                    .andExpect(status().isOk());
            verify(transactionService).findPotentialTransfers(USER_ID);
        }
    }

    /** {@code POST /api/v1/transactions/mark-as-transfer} passes the request body's id list straight through to {@code TransactionService#markAsTransfer}. */
    @Nested
    @DisplayName("markAsTransfer")
    class MarkAsTransferTests {
        @Test
        @DisplayName("POST /mark-as-transfer should mark transactions as transfers")
        void markAsTransfer_shouldReturnOk() throws Exception {
            List<Long> ids = List.of(1L, 2L);
            mockMvc.perform(post("/api/v1/transactions/mark-as-transfer")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(ids)))
                    .andExpect(status().isOk());
            verify(transactionService).markAsTransfer(USER_ID, ids);
        }
    }

    /** A PF-831 addition: {@code POST /api/v1/transactions/unmark-as-transfer} passes the request body's id list straight through to {@code TransactionService#unmarkAsTransfer}. */
    @Nested
    @DisplayName("unmarkAsTransfer (PF-831)")
    class UnmarkAsTransferTests {
        @Test
        @DisplayName("POST /unmark-as-transfer should unmark transactions")
        void unmarkAsTransfer_shouldReturnOk() throws Exception {
            List<Long> ids = List.of(1L, 2L);
            mockMvc.perform(post("/api/v1/transactions/unmark-as-transfer")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(ids)))
                    .andExpect(status().isOk());
            verify(transactionService).unmarkAsTransfer(USER_ID, ids);
        }
    }

    /** A PF-848 addition: {@code POST /api/v1/transactions/backfill/transfer-types} returns the real corrected-row count from {@code TransactionService#backfillTransferTypes}. */
    @Nested
    @DisplayName("backfillTransferTypes (PF-848)")
    class BackfillTransferTypesTests {
        @Test
        @DisplayName("POST /backfill/transfer-types should return the corrected count")
        void backfillTransferTypes_shouldReturnCount() throws Exception {
            when(transactionService.backfillTransferTypes(USER_ID)).thenReturn(3);
            mockMvc.perform(post("/api/v1/transactions/backfill/transfer-types")
                            .with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(content().string("3"));
            verify(transactionService).backfillTransferTypes(USER_ID);
        }
    }

    /** {@code GET /api/v1/transactions} returns a {@link Page} built from request query params, and -- a PF-308 case -- a {@code tagId} query param is genuinely parsed into the {@link TransactionFilter} passed to the service, confirmed by inspecting the captured filter rather than just asserting the call happened. */
    @Nested
    @DisplayName("getTransactions")
    class GetTransactionsTests {
        @Test
        @DisplayName("GET should return paginated transactions")
        void getTransactions_shouldReturnPage() throws Exception {
            Page<TransactionDto> page = new PageImpl<>(List.of(), PageRequest.of(0, 10), 0);
            // Resolve ambiguity by explicitly using TransactionFilter class
            when(transactionService.getTransactions(eq(USER_ID), any(TransactionFilter.class), any(Pageable.class))).thenReturn(page);

            mockMvc.perform(get(BASE_URL)
                            .param("page", "0")
                            .param("size", "10"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(0)));
        }

        @Test
        @DisplayName("PF-308: GET should pass the tagId query param through to the filter")
        void getTransactions_shouldPassThroughTagId() throws Exception {
            Page<TransactionDto> page = new PageImpl<>(List.of(), PageRequest.of(0, 10), 0);
            when(transactionService.getTransactions(eq(USER_ID), any(TransactionFilter.class), any(Pageable.class))).thenReturn(page);

            mockMvc.perform(get(BASE_URL)
                            .param("tagId", "42"))
                    .andExpect(status().isOk());

            verify(transactionService).getTransactions(
                    eq(USER_ID),
                    argThat((TransactionFilter filter) -> filter.tagId() != null && filter.tagId().equals(42L)),
                    any(Pageable.class));
        }

        @Test
        @DisplayName("PF-810: GET should pass the vendorName query param through to the filter's renamed field")
        void getTransactions_shouldPassThroughVendorName() throws Exception {
            Page<TransactionDto> page = new PageImpl<>(List.of(), PageRequest.of(0, 10), 0);
            when(transactionService.getTransactions(eq(USER_ID), any(TransactionFilter.class), any(Pageable.class))).thenReturn(page);

            mockMvc.perform(get(BASE_URL)
                            .param("vendorName", "Whole Foods"))
                    .andExpect(status().isOk());

            verify(transactionService).getTransactions(
                    eq(USER_ID),
                    argThat((TransactionFilter filter) -> "Whole Foods".equals(filter.vendorName())),
                    any(Pageable.class));
        }

        @Test
        @DisplayName("PF-810: GET should bind every filter field via @ModelAttribute, not just one at a time")
        void getTransactions_shouldBindEveryFilterFieldTogether() throws Exception {
            Page<TransactionDto> page = new PageImpl<>(List.of(), PageRequest.of(0, 10), 0);
            when(transactionService.getTransactions(eq(USER_ID), any(TransactionFilter.class), any(Pageable.class))).thenReturn(page);

            mockMvc.perform(get(BASE_URL)
                            .param("accountId", "7")
                            .param("type", TransactionType.EXPENSE.name())
                            .param("description", "coffee")
                            .param("categoryName", "Dining")
                            .param("vendorName", "Starbucks")
                            .param("minAmount", "5.00")
                            .param("maxAmount", "50.00")
                            .param("startDate", "2026-01-01")
                            .param("endDate", "2026-01-31")
                            .param("tagId", "3")
                            .param("categoryId", "9"))
                    .andExpect(status().isOk());

            verify(transactionService).getTransactions(
                    eq(USER_ID),
                    argThat((TransactionFilter filter) ->
                            filter.accountId().equals(7L)
                                    && filter.type() == TransactionType.EXPENSE
                                    && "coffee".equals(filter.description())
                                    && "Dining".equals(filter.categoryName())
                                    && "Starbucks".equals(filter.vendorName())
                                    && filter.minAmount().compareTo(new BigDecimal("5.00")) == 0
                                    && filter.maxAmount().compareTo(new BigDecimal("50.00")) == 0
                                    && filter.startDate().equals(java.time.LocalDate.of(2026, 1, 1))
                                    && filter.endDate().equals(java.time.LocalDate.of(2026, 1, 31))
                                    && filter.tagId().equals(3L)
                                    && filter.categoryId().equals(9L)),
                    any(Pageable.class));
        }
    }

    /** {@code GET /api/v1/transactions/count-by-category} delegates to {@code TransactionService#getCountByCategory}. */
    @Nested
    @DisplayName("getCountByCategory")
    class GetCountByCategoryTests {
        @Test
        @DisplayName("GET /count-by-category should return counts")
        void getCountByCategory_shouldReturnList() throws Exception {
            when(transactionService.getCountByCategory(USER_ID)).thenReturn(List.of());
            mockMvc.perform(get("/api/v1/transactions/count-by-category"))
                    .andExpect(status().isOk());
        }
    }

    /** {@code GET /api/v1/transactions/existing-categories} delegates to {@code TransactionService#getCategoriesWithTransactions}. */
    @Nested
    @DisplayName("getAllCategoriesWithTransactions")
    class GetAllCategoriesWithTransactionsTests {
        @Test
        @DisplayName("GET /existing-categories should return categories")
        void getAllCategoriesWithTransactions_shouldReturnList() throws Exception {
            when(transactionService.getCategoriesWithTransactions(USER_ID)).thenReturn(List.of());
            mockMvc.perform(get("/api/v1/transactions/existing-categories"))
                    .andExpect(status().isOk());
        }
    }

    /** {@code GET /api/v1/transactions/existing-merchants} delegates to {@code TransactionService#getMerchantsWithTransactions}. */
    @Nested
    @DisplayName("getAllMerchantsWithTransactions")
    class GetAllMerchantsWithTransactionsTests {
        @Test
        @DisplayName("GET /existing-merchants should return merchants")
        void getAllMerchantsWithTransactions_shouldReturnList() throws Exception {
            when(transactionService.getMerchantsWithTransactions(USER_ID)).thenReturn(List.of());
            mockMvc.perform(get("/api/v1/transactions/existing-merchants"))
                    .andExpect(status().isOk());
        }
    }

    /** {@code POST /api/v1/transactions} creates the transaction and returns the affected-row count, and returns a 400 for a request missing required fields. */
    @Nested
    @DisplayName("createTransaction")
    class CreateTransactionTests {
        @Test
        @DisplayName("POST should create a new transaction and return rows affected")
        void createTransaction_shouldReturnRowsAffected() throws Exception {
            TransactionCreateRequest request = TransactionCreateRequest.builder()
                    .accountId(10L)
                    .amount(new BigDecimal("100.00"))
                    .transactionDate(OffsetDateTime.now())
                    .description("Test")
                    .type("EXPENSE")
                    .build();

            when(transactionService.createTransaction(eq(USER_ID), any(TransactionCreateRequest.class))).thenReturn(1);

            mockMvc.perform(post(BASE_URL)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isCreated())
                    .andExpect(content().string("1"));
        }

        @Test
        @DisplayName("POST should return 400 when validation fails")
        void createTransaction_shouldReturn400() throws Exception {
            TransactionCreateRequest request = TransactionCreateRequest.builder().build(); // Missing required fields

            mockMvc.perform(post(BASE_URL)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest());
        }
    }

    /** {@code PATCH /api/v1/transactions/bulk} passes the request body's update list straight through to {@code TransactionService#updateTransactionsBulk} and returns its aggregated affected-row count. */
    @Nested
    @DisplayName("updateTransactionsBulk")
    class UpdateTransactionsBulkTests {
        @Test
        @DisplayName("PATCH /bulk should update multiple transactions")
        void updateTransactionsBulk_shouldReturnOk() throws Exception {
            TransactionUpdateRequest request = TransactionUpdateRequest.builder()
                    .id(1L)
                    .accountId(1L)
                    .amount(BigDecimal.ONE)
                    .transactionDate(OffsetDateTime.now())
                    .description("T")
                    .type("EXPENSE")
                    .build();
            List<TransactionUpdateRequest> requests = List.of(request);

            when(transactionService.updateTransactionsBulk(eq(USER_ID), anyList())).thenReturn(1);

            mockMvc.perform(patch("/api/v1/transactions/bulk")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(requests)))
                    .andExpect(status().isOk())
                    .andExpect(content().string("1"));
        }
    }

    /** {@code DELETE /api/v1/transactions/bulk} passes the request body's id list straight through to {@code TransactionService#deleteTransactions} and returns 204. */
    @Nested
    @DisplayName("deleteTransactionsBulk")
    class DeleteTransactionsBulkTests {
        @Test
        @DisplayName("DELETE /bulk should remove multiple transactions")
        void deleteTransactionsBulk_shouldReturnNoContent() throws Exception {
            List<Long> ids = List.of(1L, 2L);
            mockMvc.perform(delete("/api/v1/transactions/bulk")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(ids)))
                    .andExpect(status().isNoContent());
            verify(transactionService).deleteTransactions(USER_ID, ids);
        }
    }

    /** {@code PUT /api/v1/transactions} updates the single transaction and returns the affected-row count. */
    @Nested
    @DisplayName("updateTransaction")
    class UpdateTransactionTests {
        @Test
        @DisplayName("PUT should update transaction and return status")
        void updateTransaction_shouldReturnOk() throws Exception {
            TransactionUpdateRequest request = TransactionUpdateRequest.builder()
                    .id(TRANSACTION_ID)
                    .accountId(1L)
                    .amount(new BigDecimal("150.00"))
                    .transactionDate(OffsetDateTime.now())
                    .description("Updated")
                    .type("EXPENSE")
                    .build();

            when(transactionService.updateTransaction(eq(USER_ID), any(TransactionUpdateRequest.class))).thenReturn(1);

            mockMvc.perform(put(BASE_URL)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(content().string("1"));
        }
    }

    /** {@code DELETE /api/v1/transactions/{id}} returns 204 once {@code securityService.isTransactionOwner} authorizes the request, delegating the actual delete to {@code TransactionService#deleteTransaction}. */
    @Nested
    @DisplayName("deleteTransaction")
    class DeleteTransactionTests {
        @Test
        @DisplayName("DELETE should remove transaction")
        void deleteTransaction_shouldReturnNoContent() throws Exception {
            when(securityService.isTransactionOwner(eq(TRANSACTION_ID), any())).thenReturn(true);

            mockMvc.perform(delete("/api/v1/transactions/{id}", TRANSACTION_ID)
                            .with(csrf()))
                    .andExpect(status().isNoContent());
            verify(transactionService).deleteTransaction(USER_ID, TRANSACTION_ID);
        }
    }

    /** {@code DELETE} returns 404 when an authorized caller's transaction is nonetheless not found -- {@code TransactionService#deleteTransaction} throwing {@link ResourceNotFoundException} after {@code securityService.isTransactionOwner} already passed. */
    @Nested
    @DisplayName("Error Handling")
    class ErrorHandlingTests {
        @Test
        @DisplayName("DELETE should return 404 when transaction not found")
        void deleteTransaction_shouldReturn404() throws Exception {
            when(securityService.isTransactionOwner(eq(TRANSACTION_ID), any())).thenReturn(true);

            org.mockito.Mockito.doThrow(new ResourceNotFoundException("Not found"))
                    .when(transactionService).deleteTransaction(USER_ID, TRANSACTION_ID);

            mockMvc.perform(delete("/api/v1/transactions/{id}", TRANSACTION_ID)
                            .with(csrf()))
                    .andExpect(status().isNotFound());
        }
    }

    /** {@code GET /api/v1/transactions/descriptions} returns the authenticated user's distinct transaction descriptions, passing search, unlinkedOnly and paging to the service. */
    @Nested
    @DisplayName("getDescriptions")
    class GetDescriptionsTests {
        @Test
        @DisplayName("GET /descriptions should return the page and pass search, unlinkedOnly and paging")
        void getDescriptions_shouldReturnPage() throws Exception {
            // arrange
            Page<TransactionDescriptionDto> page = new PageImpl<>(
                    List.of(new TransactionDescriptionDto("Costco", 3L, 7L, "Costco Wholesale")), PageRequest.of(1, 5), 6);
            when(transactionDescriptionService.getDescriptions(eq(USER_ID), eq("cos"), eq(true), any(Pageable.class))).thenReturn(page);

            // act & assert & verify
            mockMvc.perform(get(BASE_URL + "/descriptions")
                            .param("search", "cos").param("unlinkedOnly", "true")
                            .param("page", "1").param("size", "5"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].description").value("Costco"))
                    .andExpect(jsonPath("$.content[0].transactionCount").value(3))
                    .andExpect(jsonPath("$.content[0].merchantId").value(7))
                    .andExpect(jsonPath("$.content[0].merchantName").value("Costco Wholesale"));
            verify(transactionDescriptionService).getDescriptions(eq(USER_ID), eq("cos"), eq(true), argThat((Pageable p) -> p.getPageNumber() == 1 && p.getPageSize() == 5));
        }

        @Test
        @DisplayName("GET /descriptions should default unlinkedOnly to false")
        void getDescriptions_shouldDefaultUnlinkedOnly() throws Exception {
            // arrange
            when(transactionDescriptionService.getDescriptions(eq(USER_ID), isNull(), eq(false), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of()));

            // act & assert & verify
            mockMvc.perform(get(BASE_URL + "/descriptions")).andExpect(status().isOk());
            verify(transactionDescriptionService).getDescriptions(eq(USER_ID), isNull(), eq(false), any(Pageable.class));
        }

        @Test
        @WithAnonymousUser
        @DisplayName("GET /descriptions should reject an unauthenticated caller")
        void getDescriptions_requiresAuthentication() throws Exception {
            // act & assert & verify -- no custom authentication entry point, so spring security answers 403
            mockMvc.perform(get(BASE_URL + "/descriptions")).andExpect(status().isForbidden());

            verifyNoInteractions(transactionService);
        }
    }

    /** {@code GET /api/v1/transactions/description-groups} returns grouped descriptions, passing search, unlinkedOnly (default true) and paging to the service. */
    @Nested
    @DisplayName("getDescriptionGroups")
    class GetDescriptionGroupsTests {
        @Test
        @DisplayName("GET /description-groups should return the groups, page metadata and unlinked count")
        void getDescriptionGroups_shouldReturnPage() throws Exception {
            // arrange
            TransactionDescriptionDto variant = new TransactionDescriptionDto("KROGER #431", 105L, null, null);
            DescriptionGroupPageDto page = new DescriptionGroupPageDto(
                    List.of(new DescriptionGroupDto("kroger", "KROGER", 1, 105L, List.of(variant), List.of("kroger fuel ctr"))),
                    new PagedModel.PageMetadata(5, 1, 6, 2),
                    661L);
            when(transactionDescriptionService.getDescriptionGroups(eq(USER_ID), eq("kroger -fuel"), eq(false), any(Pageable.class))).thenReturn(page);

            // act & assert & verify
            mockMvc.perform(get(BASE_URL + "/description-groups")
                            .param("search", "kroger -fuel").param("unlinkedOnly", "false")
                            .param("page", "1").param("size", "5"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].key").value("kroger"))
                    .andExpect(jsonPath("$.content[0].displayName").value("KROGER"))
                    .andExpect(jsonPath("$.content[0].variantCount").value(1))
                    .andExpect(jsonPath("$.content[0].transactionCount").value(105))
                    .andExpect(jsonPath("$.content[0].variants[0].description").value("KROGER #431"))
                    .andExpect(jsonPath("$.content[0].similarKeys[0]").value("kroger fuel ctr"))
                    .andExpect(jsonPath("$.page.totalElements").value(6))
                    .andExpect(jsonPath("$.page.number").value(1))
                    .andExpect(jsonPath("$.unlinkedDescriptionCount").value(661));
            verify(transactionDescriptionService).getDescriptionGroups(eq(USER_ID), eq("kroger -fuel"), eq(false),
                    argThat((Pageable p) -> p.getPageNumber() == 1 && p.getPageSize() == 5));
        }

        @Test
        @DisplayName("GET /description-groups should default unlinkedOnly to true")
        void getDescriptionGroups_shouldDefaultUnlinkedOnly() throws Exception {
            // arrange
            when(transactionDescriptionService.getDescriptionGroups(eq(USER_ID), isNull(), eq(true), any(Pageable.class)))
                    .thenReturn(new DescriptionGroupPageDto(List.of(), new PagedModel.PageMetadata(20, 0, 0, 0), 0L));

            // act & assert & verify
            mockMvc.perform(get(BASE_URL + "/description-groups")).andExpect(status().isOk());
            verify(transactionDescriptionService).getDescriptionGroups(eq(USER_ID), isNull(), eq(true), any(Pageable.class));
        }

        @Test
        @WithAnonymousUser
        @DisplayName("GET /description-groups should reject an unauthenticated caller")
        void getDescriptionGroups_requiresAuthentication() throws Exception {
            // act & assert & verify -- no custom authentication entry point, so spring security answers 403
            mockMvc.perform(get(BASE_URL + "/description-groups")).andExpect(status().isForbidden());

            verifyNoInteractions(transactionService);
        }
    }
}
