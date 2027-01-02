package com.mayureshpatel.pfdataservice.integration;

import com.mayureshpatel.pfdataservice.BaseIntegrationTest;
import com.mayureshpatel.pfdataservice.repository.budget.BudgetRepository;
import com.mayureshpatel.pfdataservice.security.WithCustomMockUser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class BudgetConcurrentCreateIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoSpyBean
    private BudgetRepository budgetRepository;

    @Test
    @DisplayName("POST /budgets should report a duplicate that slips past the pre-check with the pre-check message (PF-1009)")
    @WithCustomMockUser(id = 1009L)
    @Sql(statements = {
            "INSERT INTO users (id, username, email, password_hash, last_updated_by, created_at) VALUES (1009, 'pf1009user', 'pf1009@example.com', 'hash', 'system', NOW()) ON CONFLICT DO NOTHING;",
            "INSERT INTO categories (id, user_id, name, color, type) VALUES (10091, 1009, 'PF1009 Race', '#000000', 'EXPENSE') ON CONFLICT DO NOTHING;",
            "INSERT INTO budgets (id, user_id, category_id, amount, month, year) VALUES (10091, 1009, 10091, 100.00, 1, 2026) ON CONFLICT DO NOTHING;"
    })
    void shouldTranslateDuplicateThatPassedPreCheck() throws Exception {
        doReturn(Optional.empty()).when(budgetRepository)
                .findByUserIdAndCategoryIdAndMonthAndYearAndDeletedAtIsNull(1009L, 10091L, 1, 2026);
        String body = """
                {"userId": 1009, "categoryId": 10091, "amount": 250.00, "month": 1, "year": 2026}
                """;

        mockMvc.perform(post("/api/v1/budgets").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BUDGET_EXISTS"))
                .andExpect(jsonPath("$.detail")
                        .value("A budget already exists for this category in the specified month and year."));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM budgets WHERE category_id = 10091", Integer.class)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT amount FROM budgets WHERE category_id = 10091", BigDecimal.class))
                .isEqualByComparingTo("100.00");
    }
}
