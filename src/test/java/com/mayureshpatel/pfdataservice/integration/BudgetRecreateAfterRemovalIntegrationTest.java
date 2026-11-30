package com.mayureshpatel.pfdataservice.integration;

import com.mayureshpatel.pfdataservice.BaseIntegrationTest;
import com.mayureshpatel.pfdataservice.security.WithCustomMockUser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * PF-916: budgets are soft-deleted ({@code deleted_at}), so a removed budget must not block a new
 * one for the same category, month and year, while two live budgets for that key must still be
 * impossible. Runs against a real Postgres because the failure was the database's own unique key
 * covering soft-deleted rows, which a mocked repository can't observe.
 */
@AutoConfigureMockMvc
class BudgetRecreateAfterRemovalIntegrationTest extends BaseIntegrationTest {

    private static final String BUDGETS = "/api/v1/budgets";
    private static final String COUNT_LIVE = "SELECT COUNT(*) FROM budgets WHERE category_id = ? AND deleted_at IS NULL";
    private static final String COUNT_ALL = "SELECT COUNT(*) FROM budgets WHERE category_id = ?";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /**
     * A create request for the given category in January 2026.
     *
     * @param userId     the signed-in user's id
     * @param categoryId the category to budget
     * @param amount     the budget amount
     * @return the request body as json
     */
    private static String createBody(long userId, long categoryId, String amount) {
        return """
                {"userId": %d, "categoryId": %d, "amount": %s, "month": 1, "year": 2026}
                """.formatted(userId, categoryId, amount);
    }

    @Test
    @DisplayName("POST /budgets should create a budget again for a category and month whose budget was removed (PF-916)")
    @WithCustomMockUser(id = 916L)
    @Sql(statements = {
            "INSERT INTO users (id, username, email, password_hash, last_updated_by, created_at) VALUES (916, 'pf916user', 'pf916@example.com', 'hash', 'system', NOW()) ON CONFLICT DO NOTHING;",
            "INSERT INTO categories (id, user_id, name, color, type) VALUES (9161, 916, 'PF916 Recreated', '#000000', 'EXPENSE') ON CONFLICT DO NOTHING;",
            "INSERT INTO budgets (id, user_id, category_id, amount, month, year) VALUES (9161, 916, 9161, 100.00, 1, 2026) ON CONFLICT DO NOTHING;"
    })
    void shouldRecreateBudgetAfterItWasRemoved() throws Exception {
        // arrange -- remove the budget through the same endpoint the ui uses (soft delete)
        mockMvc.perform(delete(BUDGETS + "/9161").with(csrf()))
                .andExpect(status().isNoContent());

        // act
        mockMvc.perform(post(BUDGETS).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(createBody(916L, 9161L, "250.00")))
                .andExpect(status().isCreated());

        // assert & verify -- the removed row stays as history, the new one is the only live one
        assertThat(jdbcTemplate.queryForObject(COUNT_LIVE, Integer.class, 9161L)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(COUNT_ALL, Integer.class, 9161L)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT amount FROM budgets WHERE category_id = 9161 AND deleted_at IS NULL", BigDecimal.class))
                .isEqualByComparingTo("250.00");
    }

    @Test
    @DisplayName("POST /budgets should still refuse a second live budget for the same category and month (PF-916)")
    @WithCustomMockUser(id = 917L)
    @Sql(statements = {
            "INSERT INTO users (id, username, email, password_hash, last_updated_by, created_at) VALUES (917, 'pf916user2', 'pf916b@example.com', 'hash', 'system', NOW()) ON CONFLICT DO NOTHING;",
            "INSERT INTO categories (id, user_id, name, color, type) VALUES (9171, 917, 'PF916 Live Twice', '#000000', 'EXPENSE') ON CONFLICT DO NOTHING;",
            "INSERT INTO budgets (id, user_id, category_id, amount, month, year) VALUES (9171, 917, 9171, 100.00, 1, 2026) ON CONFLICT DO NOTHING;"
    })
    void shouldRefuseSecondLiveBudget() throws Exception {
        // act
        mockMvc.perform(post(BUDGETS).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(createBody(917L, 9171L, "250.00")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail")
                        .value("A budget already exists for this category in the specified month and year."));

        // assert & verify
        assertThat(jdbcTemplate.queryForObject(COUNT_ALL, Integer.class, 9171L)).isEqualTo(1);
    }

    @Test
    @DisplayName("the database itself should allow only one live budget per user, category, month and year (PF-916)")
    @Sql(statements = {
            "INSERT INTO users (id, username, email, password_hash, last_updated_by, created_at) VALUES (918, 'pf916user3', 'pf916c@example.com', 'hash', 'system', NOW()) ON CONFLICT DO NOTHING;",
            "INSERT INTO categories (id, user_id, name, color, type) VALUES (9181, 918, 'PF916 Index', '#000000', 'EXPENSE') ON CONFLICT DO NOTHING;",
            "INSERT INTO budgets (id, user_id, category_id, amount, month, year, deleted_at) VALUES (9181, 918, 9181, 100.00, 1, 2026, NOW()) ON CONFLICT DO NOTHING;",
            "INSERT INTO budgets (id, user_id, category_id, amount, month, year) VALUES (9182, 918, 9181, 200.00, 1, 2026) ON CONFLICT DO NOTHING;"
    })
    void shouldAllowOnlyOneLiveBudgetPerKey() {
        // arrange -- a removed and a live budget for the same key were both seeded above

        // act & assert & verify -- a second live row for that key is refused by the index
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO budgets (user_id, category_id, amount, month, year) VALUES (918, 9181, 300.00, 1, 2026)"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_budgets_user_category_month_year_live");
        assertThat(jdbcTemplate.queryForObject(COUNT_ALL, Integer.class, 9181L)).isEqualTo(2);
    }
}
