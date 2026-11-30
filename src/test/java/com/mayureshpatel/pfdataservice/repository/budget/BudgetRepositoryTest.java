package com.mayureshpatel.pfdataservice.repository.budget;

import com.mayureshpatel.pfdataservice.domain.budget.Budget;
import com.mayureshpatel.pfdataservice.dto.budget.BudgetCreateRequest;
import com.mayureshpatel.pfdataservice.dto.budget.BudgetStatusDto;
import com.mayureshpatel.pfdataservice.dto.budget.BudgetUpdateRequest;
import com.mayureshpatel.pfdataservice.repository.BaseRepositoryTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@Import(BudgetRepository.class)
@DisplayName("BudgetRepository Integration Tests (PostgreSQL)")
class BudgetRepositoryTest extends BaseRepositoryTest {

    @Autowired
    private BudgetRepository budgetRepository;

    private static final Long USER_1 = 1L;
    private static final BigDecimal RENT_AMOUNT = new BigDecimal("1500.00");
    private static final Long CAT_RENT = 6L;
    private static final Long CAT_HOUSING = 1L;

    @Nested
    @DisplayName("CRUD Operations")
    class CrudTests {
        @Test
        @DisplayName("should insert and find budget")
        void shouldInsertAndFind() {
            BudgetCreateRequest request = BudgetCreateRequest.builder()
                    .userId(USER_1)
                    .categoryId(CAT_RENT)
                    .amount(RENT_AMOUNT)
                    .month(3)
                    .year(2026)
                    .build();

            int newId = budgetRepository.insert(request);
            Optional<Budget> budget = budgetRepository.findByUserIdAndCategoryIdAndMonthAndYearAndDeletedAtIsNull(USER_1, CAT_RENT, 3, 2026);

            assertTrue(budget.isPresent());
            assertEquals(0, RENT_AMOUNT.compareTo(budget.get().getAmount()));
            assertEquals(budget.get().getId(), (long) newId);
        }

        @Test
        @DisplayName("should update budget amount")
        void shouldUpdate() {
            BudgetCreateRequest create = BudgetCreateRequest.builder()
                    .userId(USER_1).categoryId(CAT_RENT).amount(BigDecimal.TEN).month(4).year(2026).build();
            budgetRepository.insert(create);
            Budget budget = budgetRepository.findByUserIdAndCategoryIdAndMonthAndYearAndDeletedAtIsNull(USER_1, CAT_RENT, 4, 2026).orElseThrow();

            BudgetUpdateRequest update = BudgetUpdateRequest.builder()
                    .id(budget.getId())
                    .amount(new BigDecimal("20.00"))
                    .build();

            int rows = budgetRepository.update(update);

            assertEquals(1, rows);
            Budget updated = budgetRepository.findById(budget.getId()).orElseThrow();
            assertEquals(0, new BigDecimal("20.00").compareTo(updated.getAmount()));
        }

        @Test
        @DisplayName("should soft delete budget")
        void shouldDelete() {
            BudgetCreateRequest create = BudgetCreateRequest.builder()
                    .userId(USER_1).categoryId(CAT_RENT).amount(BigDecimal.TEN).month(5).year(2026).build();
            budgetRepository.insert(create);
            Budget budget = budgetRepository.findByUserIdAndCategoryIdAndMonthAndYearAndDeletedAtIsNull(USER_1, CAT_RENT, 5, 2026).orElseThrow();

            int rows = budgetRepository.delete(budget);

            assertEquals(1, rows);
            assertTrue(budgetRepository.findById(budget.getId()).isEmpty());
        }

        @Test
        @DisplayName("should purge only the soft-deleted budgets of the category (PF-876)")
        void shouldPurgeOnlySoftDeletedBudgets() {
            budgetRepository.insert(BudgetCreateRequest.builder()
                    .userId(USER_1).categoryId(CAT_RENT).amount(BigDecimal.TEN).month(6).year(2026).build());
            budgetRepository.insert(BudgetCreateRequest.builder()
                    .userId(USER_1).categoryId(CAT_RENT).amount(BigDecimal.TEN).month(7).year(2026).build());
            Budget removed = budgetRepository.findByUserIdAndCategoryIdAndMonthAndYearAndDeletedAtIsNull(USER_1, CAT_RENT, 6, 2026).orElseThrow();
            budgetRepository.delete(removed);

            int rows = budgetRepository.deleteSoftDeletedByUserIdAndCategoryId(USER_1, CAT_RENT);

            assertEquals(1, rows);
            assertTrue(budgetRepository.findByUserIdAndCategoryIdAndMonthAndYearAndDeletedAtIsNull(USER_1, CAT_RENT, 7, 2026).isPresent());
            assertEquals(0, budgetRepository.deleteSoftDeletedByUserIdAndCategoryId(USER_1, CAT_RENT));
        }

        @Test
        @DisplayName("should handle delete by ID directly")
        void shouldDeleteById() {
            int rows = budgetRepository.deleteById(999L);
            assertEquals(0, rows);
        }
        
        @Test
        @DisplayName("should return 0 when deleting budget with no ID")
        void shouldHandleNoIdDelete() {
            assertEquals(0, budgetRepository.delete(Budget.builder().build()));
        }
    }

    @Nested
    @DisplayName("Query Operations")
    class QueryTests {
        @Test
        @DisplayName("should find all budgets for user ordered by period")
        void shouldFindAllForUser() {
            budgetRepository.insert(BudgetCreateRequest.builder().userId(USER_1).categoryId(1L).amount(BigDecimal.ONE).month(1).year(2026).build());
            budgetRepository.insert(BudgetCreateRequest.builder().userId(USER_1).categoryId(2L).amount(BigDecimal.ONE).month(2).year(2026).build());

            List<Budget> result = budgetRepository.findByUserIdAndDeletedAtIsNullOrderByYearDescMonthDesc(USER_1);

            assertTrue(result.size() >= 2);
            assertEquals(2, result.get(0).getMonth());
            assertEquals(1, result.get(1).getMonth());
        }

        @Test
        @DisplayName("PF-320: should return a Page honoring the requested page size, with total count matching the full unpaginated list")
        void shouldFindAllForUserPaged() {
            budgetRepository.insert(BudgetCreateRequest.builder().userId(USER_1).categoryId(1L).amount(BigDecimal.ONE).month(3).year(2026).build());
            budgetRepository.insert(BudgetCreateRequest.builder().userId(USER_1).categoryId(2L).amount(BigDecimal.ONE).month(4).year(2026).build());
            int fullCount = budgetRepository.findByUserIdAndDeletedAtIsNullOrderByYearDescMonthDesc(USER_1).size();
            Pageable pageable = PageRequest.of(0, 1);

            Page<Budget> result = budgetRepository.findByUserIdAndDeletedAtIsNullOrderByYearDescMonthDesc(USER_1, pageable);

            assertEquals(1, result.getContent().size());
            assertEquals(fullCount, result.getTotalElements());
        }

        @Test
        @DisplayName("PF-320: should return every budget, not throw, when called with Pageable.unpaged()")
        void shouldFindAllForUserUnpaged() {
            int fullCount = budgetRepository.findByUserIdAndDeletedAtIsNullOrderByYearDescMonthDesc(USER_1).size();

            Page<Budget> result = budgetRepository.findByUserIdAndDeletedAtIsNullOrderByYearDescMonthDesc(
                    USER_1, Pageable.unpaged());

            assertEquals(fullCount, result.getContent().size());
            assertEquals(fullCount, result.getTotalElements());
        }

        @Test
        @DisplayName("should find budgets by month and year")
        void shouldFindByMonthYear() {
            budgetRepository.insert(BudgetCreateRequest.builder().userId(USER_1).categoryId(1L).amount(BigDecimal.ONE).month(6).year(2026).build());

            List<Budget> result = budgetRepository.findByUserIdAndMonthAndYearAndDeletedAtIsNull(USER_1, 6, 2026);

            assertEquals(1, result.size());
        }

        @Test
        @DisplayName("should count active budgets for a category, excluding soft-deleted ones")
        void shouldCountByCategoryIdExcludingDeleted() {
            budgetRepository.insert(BudgetCreateRequest.builder().userId(USER_1).categoryId(CAT_RENT).amount(BigDecimal.TEN).month(7).year(2026).build());
            Budget budget = budgetRepository.findByUserIdAndCategoryIdAndMonthAndYearAndDeletedAtIsNull(USER_1, CAT_RENT, 7, 2026).orElseThrow();

            long countBeforeDelete = budgetRepository.countByCategoryIdAndDeletedAtIsNull(CAT_RENT);
            budgetRepository.delete(budget);
            long countAfterDelete = budgetRepository.countByCategoryIdAndDeletedAtIsNull(CAT_RENT);

            assertEquals(1, countBeforeDelete);
            assertEquals(0, countAfterDelete);
        }

        @Test
        @DisplayName("should count zero budgets for a category with none")
        void shouldCountByCategoryIdZeroWhenNoBudget() {
            long count = budgetRepository.countByCategoryIdAndDeletedAtIsNull(2L);

            assertEquals(0, count);
        }
    }

    @Nested
    @DisplayName("Budget Status (Aggregation)")
    class StatusTests {
        @Test
        @DisplayName("should calculate budget status including spending from baseline")
        void shouldCalculateStatus() {
            budgetRepository.insert(BudgetCreateRequest.builder()
                    .userId(USER_1)
                    .categoryId(CAT_RENT)
                    .amount(new BigDecimal("2000.00"))
                    .month(9)
                    .year(2025)
                    .build());

            List<BudgetStatusDto> status = budgetRepository.findBudgetStatusByUserIdAndMonthAndYear(USER_1, 9, 2025);

            assertFalse(status.isEmpty());
            BudgetStatusDto rentStatus = status.stream()
                    .filter(s -> "Rent".equals(s.category().name()))
                    .findFirst()
                    .orElseThrow();

            assertEquals(0, new BigDecimal("2000.00").compareTo(rentStatus.budgetedAmount()));
            assertEquals(0, RENT_AMOUNT.compareTo(rentStatus.spentAmount()));
            assertEquals(0, new BigDecimal("500.00").compareTo(rentStatus.remainingAmount()));
            assertEquals(75.0, rentStatus.percentageUsed());
        }

        @Test
        @DisplayName("PF-959: should roll a limitless subcategory's spending into its budgeted parent")
        void shouldRollSubcategorySpendingIntoBudgetedParent() {
            budgetRepository.insert(BudgetCreateRequest.builder()
                    .userId(USER_1).categoryId(CAT_HOUSING).amount(new BigDecimal("3000.00")).month(9).year(2025).build());

            List<BudgetStatusDto> status = budgetRepository.findBudgetStatusByUserIdAndMonthAndYear(USER_1, 9, 2025);

            BudgetStatusDto housing = status.stream()
                    .filter(s -> CAT_HOUSING.equals(s.category().id()))
                    .findFirst().orElseThrow();
            assertEquals(0, RENT_AMOUNT.compareTo(housing.spentAmount()));
            assertEquals(0, RENT_AMOUNT.compareTo(housing.remainingAmount()));
            assertTrue(status.stream().noneMatch(s -> CAT_RENT.equals(s.category().id())),
                    "rent's spending is inside housing, so it must not also be listed as unbudgeted");
        }

        @Test
        @DisplayName("PF-959: should keep a subcategory's spending when it has its own limit")
        void shouldKeepSpendingOfSubcategoryWithOwnLimit() {
            budgetRepository.insert(BudgetCreateRequest.builder()
                    .userId(USER_1).categoryId(CAT_HOUSING).amount(new BigDecimal("3000.00")).month(9).year(2025).build());
            budgetRepository.insert(BudgetCreateRequest.builder()
                    .userId(USER_1).categoryId(CAT_RENT).amount(new BigDecimal("2000.00")).month(9).year(2025).build());

            List<BudgetStatusDto> status = budgetRepository.findBudgetStatusByUserIdAndMonthAndYear(USER_1, 9, 2025);

            BudgetStatusDto housing = status.stream()
                    .filter(s -> CAT_HOUSING.equals(s.category().id()))
                    .findFirst().orElseThrow();
            BudgetStatusDto rent = status.stream()
                    .filter(s -> CAT_RENT.equals(s.category().id()))
                    .findFirst().orElseThrow();
            assertEquals(0, BigDecimal.ZERO.compareTo(housing.spentAmount()));
            assertEquals(0, RENT_AMOUNT.compareTo(rent.spentAmount()));
        }

        @Test
        @DisplayName("should include unbudgeted categories with spending")
        void shouldIncludeUnbudgeted() {
            List<BudgetStatusDto> status = budgetRepository.findBudgetStatusByUserIdAndMonthAndYear(USER_1, 10, 2025);

            assertTrue(status.stream().anyMatch(s -> "Rent".equals(s.category().name()) && s.budgetedAmount().compareTo(BigDecimal.ZERO) == 0));
        }
    }
}
