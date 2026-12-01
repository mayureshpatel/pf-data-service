package com.mayureshpatel.pfdataservice.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mayureshpatel.pfdataservice.BaseIntegrationTest;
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
import java.util.List;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class BulkTransactionDeleteIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Test
    @DisplayName("PF-1014: DELETE /transactions/bulk removes 60 rows on one account and one on another, "
            + "leaving each balance where deleting the rows one by one would")
    @WithCustomMockUser(id = 1014L)
    @Sql(statements = {
            "INSERT INTO users (id, username, email, password_hash, last_updated_by, created_at) VALUES (1014, 'pf1014user', 'pf1014@example.com', 'hash', 'system', NOW()) ON CONFLICT DO NOTHING;",
            "INSERT INTO accounts (id, user_id, name, type, current_balance, bank_name) VALUES (1014, 1014, 'Bulk Account', 'CHECKING', 1000.00, 'STANDARD') ON CONFLICT DO NOTHING;",
            "INSERT INTO accounts (id, user_id, name, type, current_balance, bank_name) VALUES (1015, 1014, 'Other Account', 'CHECKING', 500.00, 'STANDARD') ON CONFLICT DO NOTHING;",
            "INSERT INTO transactions (id, account_id, amount, date, description, type) SELECT 101400 + n, 1014, 5.00, NOW(), 'Bulk row ' || n, 'EXPENSE' FROM generate_series(0, 59) AS n ON CONFLICT DO NOTHING;",
            "INSERT INTO transactions (id, account_id, amount, date, description, type) VALUES (101500, 1015, 20.00, NOW(), 'Other row', 'INCOME') ON CONFLICT DO NOTHING;"
    })
    void shouldDeleteManyRowsAndUndoEachAccountOnce() throws Exception {
        List<Long> ids = LongStream.concat(LongStream.range(101400, 101460), LongStream.of(101500)).boxed().toList();

        mockMvc.perform(delete("/api/v1/transactions/bulk")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ids)))
                .andExpect(status().isNoContent());

        assertTrue(transactionRepository.findAllById(1014L, ids).isEmpty());
        assertEquals(0, new BigDecimal("1300.00").compareTo(accountRepository.findById(1014L).orElseThrow().getCurrentBalance()));
        assertEquals(0, new BigDecimal("480.00").compareTo(accountRepository.findById(1015L).orElseThrow().getCurrentBalance()));
    }
}
