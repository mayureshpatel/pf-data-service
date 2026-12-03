package com.mayureshpatel.pfdataservice.controller;

import com.mayureshpatel.pfdataservice.domain.account.BalanceMode;
import com.mayureshpatel.pfdataservice.domain.bank.BankName;
import com.mayureshpatel.pfdataservice.dto.account.*;
import com.mayureshpatel.pfdataservice.dto.currency.CurrencyDto;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.security.WithCustomMockUser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@DisplayName("AccountController Unit Tests")
@WithCustomMockUser()
class AccountControllerTest extends BaseControllerTest {
    private static final String BALANCE_PATH = "/balance";

    private static final Long ACCOUNT_ID = 101L;
    private static final String BASE_URL = "/api/v1/accounts";
    private static final String CURRENCY_USD = "USD";
    private static final String JSON_PATH_TITLE = "$.title";
    private static final String JSON_PATH_DETAIL = "$.detail";
    private static final String ACCOUNT_TYPE_SAVINGS = "SAVINGS";

    @Nested
    @DisplayName("getAccounts")
    class GetAccountsTests {

        @Test
        @DisplayName("GET should return list of accounts")
        void getAccounts_shouldReturnListOfAccounts() throws Exception {
            String url = BASE_URL;
            AccountDto accountDto = new AccountDto(
                    ACCOUNT_ID,
                    null,
                    "Checking Account",
                    AccountTypeDto.builder().code("CHECKING").build(),
                    new BigDecimal("1000.00"),
                    CurrencyDto.builder().code(CURRENCY_USD).build(),
                    BankName.CAPITAL_ONE,
                    1L,
                    BalanceMode.DERIVED,
                    null,
                    null,
                    12L
            );

            when(accountService.getAllAccountsByUserId(USER_ID)).thenReturn(List.of(accountDto));

            mockMvc.perform(get(url))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].id").value(ACCOUNT_ID))
                    .andExpect(jsonPath("$[0].name").value("Checking Account"))
                    .andExpect(jsonPath("$[0].currentBalance").value(1000.00))
                    .andExpect(jsonPath("$[0].bank").value("CAPITAL_ONE"))
                    .andExpect(jsonPath("$[0].transactionCount").value(12));

            verify(accountService).getAllAccountsByUserId(USER_ID);
        }

        @Test
        @DisplayName("GET should return empty list when no accounts exist")
        void getAccounts_shouldReturnEmptyList() throws Exception {
            when(accountService.getAllAccountsByUserId(USER_ID)).thenReturn(Collections.emptyList());

            mockMvc.perform(get(BASE_URL))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$", hasSize(0)));

            verify(accountService).getAllAccountsByUserId(USER_ID);
        }

        @Test
        @DisplayName("GET should return 500 Internal Server Error when service throws an unhandled exception")
        void getAccounts_shouldReturn500WhenServiceFails() throws Exception {
            when(accountService.getAllAccountsByUserId(USER_ID))
                    .thenThrow(new RuntimeException("Database connection failure"));

            mockMvc.perform(get(BASE_URL))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath(JSON_PATH_TITLE).value("Internal Server Error"))
                    .andExpect(jsonPath(JSON_PATH_DETAIL).value("An unexpected internal error occurred. Please contact support."))
                    .andExpect(jsonPath("$.instance").value(BASE_URL));
        }
    }

    @Nested
    @DisplayName("createAccount")
    class CreateAccountTests {

        @Test
        @DisplayName("POST should create a new account and return its ID")
        void createAccount_shouldCreateNewAccount() throws Exception {
            AccountCreateRequest request = AccountCreateRequest.builder()
                    .name("Savings")
                    .type(ACCOUNT_TYPE_SAVINGS)
                    .startingBalance(new BigDecimal("500.00"))
                    .currencyCode(CURRENCY_USD)
                    .bankName("DISCOVER")
                    .build();

            when(accountService.createAccount(eq(USER_ID), any(AccountCreateRequest.class))).thenReturn(ACCOUNT_ID.intValue());

            mockMvc.perform(post(BASE_URL)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isCreated())
                    .andExpect(content().string(ACCOUNT_ID.toString()));

            verify(accountService).createAccount(eq(USER_ID), any(AccountCreateRequest.class));
        }

        @Test
        @DisplayName("POST should return 400 Bad Request when validation fails")
        void createAccount_shouldReturn400WhenValidationFails() throws Exception {
            AccountCreateRequest request = AccountCreateRequest.builder()
                    .name("")
                    .type(ACCOUNT_TYPE_SAVINGS)
                    .startingBalance(new BigDecimal("500.00"))
                    .currencyCode("INVALID")
                    .build();

            mockMvc.perform(post(BASE_URL)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath(JSON_PATH_TITLE).value("Bad Request"))
                    .andExpect(jsonPath(JSON_PATH_DETAIL).value("Validation failed for one or more fields"))
                    .andExpect(jsonPath("$.validationErrors", hasSize(2)))
                    .andExpect(jsonPath("$.validationErrors[*].field", containsInAnyOrder("name", "currencyCode")));
        }
    }

    @Nested
    @DisplayName("updateAccount")
    class UpdateAccountTests {

        @Test
        @DisplayName("PUT should update the account and return 1")
        void updateAccount_shouldUpdateAccount() throws Exception {
            AccountUpdateRequest request = AccountUpdateRequest.builder()
                    .id(ACCOUNT_ID)
                    .name("Updated Savings")
                    .type(ACCOUNT_TYPE_SAVINGS)
                    .currencyCode(CURRENCY_USD)
                    .bankName("SYNOVUS")
                    .version(1L)
                    .build();

            when(accountService.updateAccount(eq(USER_ID), any(AccountUpdateRequest.class))).thenReturn(1);

            mockMvc.perform(put(BASE_URL)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(content().string("1"));

            verify(accountService).updateAccount(eq(USER_ID), any(AccountUpdateRequest.class));
        }

        @Test
        @DisplayName("PUT should return 400 Bad Request when ID is missing")
        void updateAccount_shouldReturn400WhenIdIsMissing() throws Exception {
            AccountUpdateRequest request = AccountUpdateRequest.builder()
                    .name("Updated Name")
                    .type(ACCOUNT_TYPE_SAVINGS)
                    .currencyCode(CURRENCY_USD)
                    .version(1L)
                    .build();

            mockMvc.perform(put(BASE_URL)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.validationErrors[0].field").value("id"));
        }

        @Test
        @DisplayName("PUT should return 403 Forbidden when user does not own the account")
        void updateAccount_shouldReturn403WhenAccessDenied() throws Exception {
            AccountUpdateRequest request = AccountUpdateRequest.builder()
                    .id(ACCOUNT_ID)
                    .name("Unauthorized Update")
                    .type(ACCOUNT_TYPE_SAVINGS)
                    .currencyCode(CURRENCY_USD)
                    .version(1L)
                    .build();

            when(accountService.updateAccount(eq(USER_ID), any(AccountUpdateRequest.class)))
                    .thenThrow(new AccessDeniedException("You do not have permission to access this resource."));

            mockMvc.perform(put(BASE_URL)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath(JSON_PATH_TITLE).value("Forbidden"))
                    .andExpect(jsonPath(JSON_PATH_DETAIL).value("You do not have permission to access this resource."));
        }
    }

    @Nested
    @DisplayName("deleteAccount")
    class DeleteAccountTests {

        @Test
        @DisplayName("DELETE should remove the account and return 204 No Content")
        void deleteAccount_shouldDeleteAccount() throws Exception {
            mockMvc.perform(delete("/api/v1/accounts/{id}", ACCOUNT_ID)
                            .with(csrf()))
                    .andExpect(status().isNoContent());

            verify(accountService).deleteAccount(USER_ID, ACCOUNT_ID);
        }

        @Test
        @DisplayName("DELETE should return 404 Not Found when account does not exist")
        void deleteAccount_shouldReturn404WhenNotFound() throws Exception {
            when(accountService.deleteAccount(USER_ID, ACCOUNT_ID))
                    .thenThrow(new ResourceNotFoundException("Account with ID " + ACCOUNT_ID + " not found"));

            mockMvc.perform(delete("/api/v1/accounts/{id}", ACCOUNT_ID)
                            .with(csrf()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath(JSON_PATH_TITLE).value("Not Found"))
                    .andExpect(jsonPath(JSON_PATH_DETAIL).value("Account with ID " + ACCOUNT_ID + " not found"));
        }

        @Test
        @DisplayName("DELETE should return 409 Conflict, not 500, when account has existing transactions (PF-193)")
        void deleteAccount_shouldReturn409WhenTransactionsExist() throws Exception {
            when(accountService.deleteAccount(USER_ID, ACCOUNT_ID))
                    .thenThrow(new IllegalStateException("Cannot delete account with existing transactions. Please delete or move the 3 transaction(s) first."));

            mockMvc.perform(delete("/api/v1/accounts/{id}", ACCOUNT_ID)
                            .with(csrf()))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath(JSON_PATH_DETAIL).value("Cannot delete account with existing transactions. Please delete or move the 3 transaction(s) first."));
        }
    }

    @Nested
    @DisplayName("reconcileAccount")
    class ReconcileAccountTests {

        @Test
        @DisplayName("POST /reconcile should update balance and return status")
        void reconcileAccount_shouldReconcile() throws Exception {
            BigDecimal newBalance = new BigDecimal("1500.00");
            AccountReconcileRequest request = AccountReconcileRequest.builder()
                    .accountId(ACCOUNT_ID)
                    .newBalance(newBalance)
                    .version(1L)
                    .build();
            when(accountService.reconcileAccount(eq(USER_ID), any(AccountReconcileRequest.class))).thenReturn(1);

            mockMvc.perform(post("/api/v1/accounts/reconcile")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(content().string("1"));

            verify(accountService).reconcileAccount(eq(USER_ID), any(AccountReconcileRequest.class));
        }

        @Test
        @DisplayName("POST /reconcile should return 400 Bad Request when version is missing")
        void reconcileAccount_shouldReturn400WhenVersionIsMissing() throws Exception {
            AccountReconcileRequest request = AccountReconcileRequest.builder()
                    .accountId(ACCOUNT_ID)
                    .newBalance(new BigDecimal("1500.00"))
                    .build();

            mockMvc.perform(post("/api/v1/accounts/reconcile")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.validationErrors[0].field").value("version"));
        }
    }

    @Nested
    @DisplayName("balance entry and history")
    class BalanceTests {

        @Test
        @DisplayName("POST /balance should record the balance and return the snapshot id")
        void recordBalance_shouldReturnId() throws Exception {
            BalanceEntryRequest request = new BalanceEntryRequest(ACCOUNT_ID, new BigDecimal("12500.00"), LocalDate.of(2026, 11, 10), 1L);
            when(accountService.recordBalance(eq(USER_ID), any(BalanceEntryRequest.class))).thenReturn(9);

            mockMvc.perform(post(BASE_URL + BALANCE_PATH)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(content().string("9"));
            verify(accountService).recordBalance(eq(USER_ID), any(BalanceEntryRequest.class));
        }

        @Test
        @DisplayName("POST /balance should return 400 when the date is missing")
        void recordBalance_shouldReturn400WhenDateMissing() throws Exception {
            BalanceEntryRequest request = new BalanceEntryRequest(ACCOUNT_ID, new BigDecimal("12500.00"), null, 1L);

            mockMvc.perform(post(BASE_URL + BALANCE_PATH)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.validationErrors[0].field").value("asOfDate"));
        }

        @Test
        @DisplayName("POST /balance should return 400 when the service rejects a derived account")
        void recordBalance_shouldReturn400ForDerivedAccount() throws Exception {
            BalanceEntryRequest request = new BalanceEntryRequest(ACCOUNT_ID, new BigDecimal("1.00"), LocalDate.of(2026, 11, 10), 1L);
            when(accountService.recordBalance(eq(USER_ID), any(BalanceEntryRequest.class)))
                    .thenThrow(new IllegalArgumentException("Balance can only be entered on a manual-balance account."));

            mockMvc.perform(post(BASE_URL + BALANCE_PATH)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("POST /balance should return 403 when the user does not own the account")
        void recordBalance_shouldReturn403WhenNotOwner() throws Exception {
            BalanceEntryRequest request = new BalanceEntryRequest(ACCOUNT_ID, new BigDecimal("1.00"), LocalDate.of(2026, 11, 10), 1L);
            when(securityService.isAccountOwner(eq(ACCOUNT_ID), any())).thenReturn(false);

            mockMvc.perform(post(BASE_URL + BALANCE_PATH)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("GET /{id}/balance-history should return the history")
        void balanceHistory_shouldReturnList() throws Exception {
            when(accountService.getBalanceHistory(USER_ID, ACCOUNT_ID)).thenReturn(List.of(
                    new AccountSnapshotDto(2L, null, LocalDate.of(2026, 11, 10), new BigDecimal("12500.00")),
                    new AccountSnapshotDto(1L, null, LocalDate.of(2026, 10, 10), new BigDecimal("12000.00"))));

            mockMvc.perform(get(BASE_URL + "/" + ACCOUNT_ID + "/balance-history"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(2)))
                    .andExpect(jsonPath("$[0].snapshotDate").value("2026-11-10"))
                    .andExpect(jsonPath("$[0].balance").value(12500.00));
        }

        @Test
        @DisplayName("GET /{id}/balance-history should return an empty list for an account with no history")
        void balanceHistory_shouldReturnEmptyList() throws Exception {
            when(accountService.getBalanceHistory(USER_ID, ACCOUNT_ID)).thenReturn(Collections.emptyList());

            mockMvc.perform(get(BASE_URL + "/" + ACCOUNT_ID + "/balance-history"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(0)));
        }

        @Test
        @DisplayName("GET /{id}/balance-history should return 403 when the user does not own the account")
        void balanceHistory_shouldReturn403WhenNotOwner() throws Exception {
            when(securityService.isAccountOwner(eq(ACCOUNT_ID), any())).thenReturn(false);

            mockMvc.perform(get(BASE_URL + "/" + ACCOUNT_ID + "/balance-history"))
                    .andExpect(status().isForbidden());
        }
    }

    @Nested
    @DisplayName("Security Tests")
    class SecurityTests {

        @Test
        @WithCustomMockUser(id = 0)
        @DisplayName("Request as different user should use that user's ID")
        void requestWithDifferentUser_shouldUseCorrectId() throws Exception {
            mockMvc.perform(get(BASE_URL))
                    .andExpect(status().isOk());

            verify(accountService).getAllAccountsByUserId(0L);
        }
    }
}
