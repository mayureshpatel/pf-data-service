package com.mayureshpatel.pfdataservice.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mayureshpatel.pfdataservice.BaseIntegrationTest;
import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionUpdateRequest;
import com.mayureshpatel.pfdataservice.repository.account.AccountRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionRepository;
import com.mayureshpatel.pfdataservice.security.WithCustomMockUser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class TransactionAccountUpdateIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Test
    @DisplayName("PUT /transactions should move a transaction to a different account and correct both balances (PF-194)")
    @WithCustomMockUser(id = 200L)
    @Sql(statements = {
            "INSERT INTO users (id, username, email, password_hash, last_updated_by, created_at) VALUES (200, 'pf194user', 'pf194@example.com', 'hash', 'system', NOW()) ON CONFLICT DO NOTHING;",
            "INSERT INTO accounts (id, user_id, name, type, current_balance, bank_name) VALUES (200, 200, 'Old Account', 'CHECKING', 1000.00, 'STANDARD') ON CONFLICT DO NOTHING;",
            "INSERT INTO accounts (id, user_id, name, type, current_balance, bank_name) VALUES (201, 200, 'New Account', 'CHECKING', 500.00, 'STANDARD') ON CONFLICT DO NOTHING;",
            "INSERT INTO transactions (id, account_id, amount, date, description, type) VALUES (200, 200, 10.00, NOW(), 'Move me', 'EXPENSE') ON CONFLICT DO NOTHING;"
    })
    void shouldMoveTransactionAndCorrectBothBalances() throws Exception {
        TransactionUpdateRequest request = TransactionUpdateRequest.builder()
                .id(200L)
                .accountId(201L)
                .amount(new BigDecimal("10.00"))
                .transactionDate(OffsetDateTime.now())
                .description("Move me")
                .type("EXPENSE")
                .build();

        mockMvc.perform(put("/api/v1/transactions")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        Transaction moved = transactionRepository.findById(200L, 200L).orElseThrow();
        assertEquals(201L, moved.getAccount().getId());
        assertEquals("CHECKING", moved.getAccount().getType().getCode());

        Account oldAccount = accountRepository.findById(200L).orElseThrow();
        Account newAccount = accountRepository.findById(201L).orElseThrow();
        assertEquals(0, new BigDecimal("1010.00").compareTo(oldAccount.getCurrentBalance()));
        assertEquals(0, new BigDecimal("490.00").compareTo(newAccount.getCurrentBalance()));
    }
}
