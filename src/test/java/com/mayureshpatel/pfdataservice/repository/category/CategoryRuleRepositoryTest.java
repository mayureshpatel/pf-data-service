package com.mayureshpatel.pfdataservice.repository.category;

import com.mayureshpatel.pfdataservice.domain.category.Category;
import com.mayureshpatel.pfdataservice.domain.category.CategoryRule;
import com.mayureshpatel.pfdataservice.domain.category.MatchType;
import com.mayureshpatel.pfdataservice.domain.user.User;
import com.mayureshpatel.pfdataservice.repository.BaseRepositoryTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@Import(CategoryRuleRepository.class)
@DisplayName("CategoryRuleRepository Integration Tests (PostgreSQL)")
class CategoryRuleRepositoryTest extends BaseRepositoryTest {

    @Autowired
    private CategoryRuleRepository repository;

    private static final Long USER_1 = 1L;
    private static final String KEYWORD_AMZN = "AMZN";
    private static final String KEYWORD_MKTP = "MKTP";

    private CategoryRule.CategoryRuleBuilder baseRuleBuilder() {
        return CategoryRule.builder()
                .priority(1)
                .matchType(MatchType.OR)
                .category(Category.builder().id(7L).build())
                .user(User.builder().id(USER_1).build());
    }

    @Nested
    @DisplayName("Find Operations")
    class FindTests {
        @Test
        @DisplayName("should find all rules by user ID ordered by priority desc and specificity desc")
        void shouldFindByUserId() {
            List<CategoryRule> result = repository.findByUserId(USER_1);

            assertEquals(3, result.size());
            assertEquals(List.of("WHOLEFDS"), result.get(0).getKeywords());
            assertEquals(List.of("SHELL"), result.get(1).getKeywords());
            assertEquals(List.of("CAFE"), result.get(2).getKeywords());

            assertNotNull(result.get(0).getCategory().getName());
        }

        @Test
        @DisplayName("PF-313: should break a full tie (same priority AND same specificity) by id "
                + "ascending, so ordering stays deterministic rather than falling to whatever order "
                + "Postgres happens to return")
        void shouldBreakFullTieByIdAscending() {
            CategoryRule ruleA = baseRuleBuilder().keywords(List.of("AAAA")).priority(5).build();
            CategoryRule ruleB = baseRuleBuilder().keywords(List.of("ZZZZ")).priority(5).build();
            Long firstInsertedId = repository.insertAndReturnId(ruleA);
            Long secondInsertedId = repository.insertAndReturnId(ruleB);

            List<CategoryRule> result = repository.findByUserId(USER_1);

            List<CategoryRule> tied = result.stream()
                    .filter(r -> r.getId().equals(firstInsertedId) || r.getId().equals(secondInsertedId))
                    .toList();
            assertEquals(2, tied.size());
            assertEquals(firstInsertedId, tied.get(0).getId());
            assertEquals(secondInsertedId, tied.get(1).getId());
        }

        @Test
        @DisplayName("PF-315: a multi-keyword rule with a longer combined keyword length is treated "
                + "as more specific (sorted before) a same-priority single-keyword rule")
        void shouldTreatMultiKeywordRuleAsMoreSpecific() {
            CategoryRule shortSingle = baseRuleBuilder().keywords(List.of("A")).priority(5).build();
            CategoryRule longMulti = baseRuleBuilder().keywords(List.of("BBBBB", "CCCCC")).priority(5).build();
            repository.insertAndReturnId(shortSingle);
            Long longMultiId = repository.insertAndReturnId(longMulti);

            List<CategoryRule> result = repository.findByUserId(USER_1);

            List<CategoryRule> newRules = result.stream()
                    .filter(r -> r.getKeywords().equals(List.of("A")) || r.getId().equals(longMultiId))
                    .toList();
            assertEquals(2, newRules.size());
            assertEquals(longMultiId, newRules.get(0).getId());
        }

        @Test
        @DisplayName("PF-315: findByUserId assembles a multi-keyword rule's full keyword set in "
                + "insertion order")
        void shouldAssembleMultiKeywordSetOnFind() {
            CategoryRule rule = baseRuleBuilder().keywords(List.of(KEYWORD_AMZN, KEYWORD_MKTP)).matchType(MatchType.AND).build();
            repository.insertAndReturnId(rule);

            List<CategoryRule> result = repository.findByUserId(USER_1);

            CategoryRule found = result.stream()
                    .filter(r -> r.getKeywords().contains(KEYWORD_AMZN))
                    .findFirst()
                    .orElseThrow();
            assertEquals(List.of(KEYWORD_AMZN, KEYWORD_MKTP), found.getKeywords());
            assertEquals(MatchType.AND, found.getMatchType());
        }
    }

    @Nested
    @DisplayName("Status & Counts")
    class StatusTests {
        @Test
        @DisplayName("should count rules for a specific category")
        void shouldCountByCategoryId() {
            long count = repository.countByCategoryId(7L);

            assertEquals(1, count);
        }

        @Test
        @DisplayName("should count zero rules for a category with none")
        void shouldCountByCategoryIdZeroWhenNoRules() {
            long count = repository.countByCategoryId(6L);

            assertEquals(0, count);
        }
    }

    @Nested
    @DisplayName("Write Operations")
    class WriteTests {
        @Test
        @DisplayName("PF-314: should insert a new category rule and return a real generated id "
                + "(previously threw DataIntegrityViolationException on every call -- the caller "
                + "never supplied an id, and explicit NULL bypasses a BIGSERIAL column's default "
                + "instead of triggering it)")
        void shouldInsert() {
            CategoryRule rule = baseRuleBuilder()
                    .keywords(List.of("TEST"))
                    .minAmount(new java.math.BigDecimal("5.00"))
                    .maxAmount(new java.math.BigDecimal("20.00"))
                    .build();

            Long generatedId = repository.insertAndReturnId(rule);

            assertNotNull(generatedId);
            assertTrue(generatedId > 0);
            CategoryRule persisted = repository.findById(generatedId).orElseThrow();
            assertEquals(List.of("TEST"), persisted.getKeywords());
            assertEquals(1, persisted.getPriority());
            assertEquals(new java.math.BigDecimal("5.00"), persisted.getMinAmount());
            assertEquals(new java.math.BigDecimal("20.00"), persisted.getMaxAmount());
        }

        @Test
        @DisplayName("PF-315: should insert all of a rule's keywords, not just the first")
        void shouldInsertAllKeywords() {
            CategoryRule rule = baseRuleBuilder().keywords(List.of(KEYWORD_AMZN, KEYWORD_MKTP, "US")).matchType(MatchType.AND).build();

            Long generatedId = repository.insertAndReturnId(rule);

            CategoryRule persisted = repository.findById(generatedId).orElseThrow();
            assertEquals(List.of(KEYWORD_AMZN, KEYWORD_MKTP, "US"), persisted.getKeywords());
            assertEquals(MatchType.AND, persisted.getMatchType());
        }

        @Test
        @DisplayName("PF-314: should actually persist an update (previously threw "
                + "UnsupportedOperationException on every call -- the repository never overrode "
                + "the interface's default, unconditionally-throwing update())")
        void shouldUpdate() {
            CategoryRule rule = baseRuleBuilder().keywords(List.of("ORIGINAL")).build();
            Long id = repository.insertAndReturnId(rule);
            CategoryRule updated = rule.toBuilder()
                    .id(id)
                    .keywords(List.of("UPDATED"))
                    .priority(99)
                    .minAmount(new java.math.BigDecimal("10.00"))
                    .maxAmount(new java.math.BigDecimal("50.00"))
                    .build();

            int rows = repository.update(updated);

            assertEquals(1, rows);
            CategoryRule persisted = repository.findById(id).orElseThrow();
            assertEquals(List.of("UPDATED"), persisted.getKeywords());
            assertEquals(99, persisted.getPriority());
            assertEquals(new java.math.BigDecimal("10.00"), persisted.getMinAmount());
            assertEquals(new java.math.BigDecimal("50.00"), persisted.getMaxAmount());
        }

        @Test
        @DisplayName("PF-315: update should wholesale replace the keyword set -- growing from one "
                + "keyword to several, and changing matchType, both take effect")
        void shouldReplaceKeywordSetOnUpdate() {
            CategoryRule rule = baseRuleBuilder().keywords(List.of("OLD")).matchType(MatchType.OR).build();
            Long id = repository.insertAndReturnId(rule);
            CategoryRule updated = rule.toBuilder()
                    .id(id)
                    .keywords(List.of("NEW1", "NEW2"))
                    .matchType(MatchType.AND)
                    .build();

            repository.update(updated);

            CategoryRule persisted = repository.findById(id).orElseThrow();
            assertEquals(List.of("NEW1", "NEW2"), persisted.getKeywords());
            assertEquals(MatchType.AND, persisted.getMatchType());
        }

        @Test
        @DisplayName("PF-314: update should affect zero rows when the userId doesn't match -- the "
                + "SQL-level ownership scope (defense-in-depth's last layer, matching the pattern "
                + "already established for accounts and merchants), not just the Controller's "
                + "@PreAuthorize or the Service's own findById+equals check")
        void shouldNotUpdateWhenUserIdDoesNotMatch() {
            CategoryRule rule = baseRuleBuilder().keywords(List.of("ORIGINAL")).build();
            Long id = repository.insertAndReturnId(rule);
            CategoryRule updateAttempt = rule.toBuilder()
                    .id(id)
                    .keywords(List.of("SHOULD_NOT_APPLY"))
                    .user(User.builder().id(999L).build())
                    .build();

            int rows = repository.update(updateAttempt);

            assertEquals(0, rows);
            CategoryRule persisted = repository.findById(id).orElseThrow();
            assertEquals(List.of("ORIGINAL"), persisted.getKeywords());
        }

        @Test
        @DisplayName("PF-315: a rejected (wrong-userId) update must not touch the rule's keywords "
                + "either -- the repository only replaces keywords when the parent row's own "
                + "ownership-scoped update actually affected a row")
        void shouldNotReplaceKeywordsWhenUserIdDoesNotMatch() {
            CategoryRule rule = baseRuleBuilder().keywords(List.of("A", "B")).build();
            Long id = repository.insertAndReturnId(rule);
            CategoryRule updateAttempt = rule.toBuilder()
                    .id(id)
                    .keywords(List.of("SHOULD_NOT_APPLY"))
                    .user(User.builder().id(999L).build())
                    .build();

            repository.update(updateAttempt);

            CategoryRule persisted = repository.findById(id).orElseThrow();
            assertEquals(List.of("A", "B"), persisted.getKeywords());
        }

        @Test
        @DisplayName("should delete a category rule by ID and UserID")
        void shouldDeleteById() {
            List<CategoryRule> existing = repository.findByUserId(USER_1);
            Long idToDelete = existing.get(0).getId();

            int rows = repository.deleteById(idToDelete, USER_1);

            assertEquals(1, rows);
            List<CategoryRule> afterDelete = repository.findByUserId(USER_1);
            assertEquals(2, afterDelete.size());
        }

        @Test
        @DisplayName("PF-315: deleting a rule also removes its keyword rows (ON DELETE CASCADE), "
                + "not just the parent row")
        void shouldCascadeDeleteKeywords() {
            CategoryRule rule = baseRuleBuilder().keywords(List.of("TEMP")).build();
            Long id = repository.insertAndReturnId(rule);

            repository.deleteById(id, USER_1);

            assertTrue(repository.findById(id).isEmpty());
        }

        @Test
        @DisplayName("should throw UnsupportedOperationException for insecure deleteById")
        void shouldThrowOnInsecureDelete() {
            assertThrows(UnsupportedOperationException.class, () -> repository.deleteById(1L));
        }
    }
}
