package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.budget.Budget;
import com.mayureshpatel.pfdataservice.domain.category.Category;
import com.mayureshpatel.pfdataservice.domain.user.User;
import com.mayureshpatel.pfdataservice.dto.budget.BudgetCreateRequest;
import com.mayureshpatel.pfdataservice.dto.budget.BudgetDto;
import com.mayureshpatel.pfdataservice.dto.budget.BudgetStatusDto;
import com.mayureshpatel.pfdataservice.dto.budget.BudgetUpdateRequest;
import com.mayureshpatel.pfdataservice.dto.category.CategoryDto;
import com.mayureshpatel.pfdataservice.exception.DuplicateBudgetException;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.repository.budget.BudgetRepository;
import com.mayureshpatel.pfdataservice.repository.category.CategoryRepository;
import com.mayureshpatel.pfdataservice.repository.user.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("BudgetService Unit Tests")
class BudgetServiceTest {

    @Mock
    private BudgetRepository budgetRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private BudgetService budgetService;

    private static final Long USER_ID = 1L;
    private static final Long CATEGORY_ID = 10L;
    private static final Long BUDGET_ID = 100L;

    @Nested
    @DisplayName("getBudgets")
    class GetBudgetsTests {
        @Test
        @DisplayName("should return filtered budgets for user, month and year")
        void shouldReturnBudgets() {
            Budget budget = Budget.builder().id(BUDGET_ID).userId(USER_ID).month(3).year(2026).build();
            when(budgetRepository.findByUserIdAndMonthAndYearAndDeletedAtIsNull(USER_ID, 3, 2026)).thenReturn(List.of(budget));

            List<BudgetDto> result = budgetService.getBudgets(USER_ID, 3, 2026);

            assertEquals(1, result.size());
            assertEquals(BUDGET_ID, result.get(0).id());
        }
    }

    @Nested
    @DisplayName("getAllBudgets")
    class GetAllBudgetsTests {
        @Test
        @DisplayName("should return a page of budgets for user ordered")
        void shouldReturnAllBudgets() {
            Budget budget = Budget.builder().id(BUDGET_ID).userId(USER_ID).build();
            Pageable pageable = PageRequest.of(0, 20);
            when(budgetRepository.findByUserIdAndDeletedAtIsNullOrderByYearDescMonthDesc(USER_ID, pageable))
                    .thenReturn(new PageImpl<>(List.of(budget), pageable, 1));

            Page<BudgetDto> result = budgetService.getAllBudgets(USER_ID, pageable);

            assertEquals(1, result.getContent().size());
            assertEquals(BUDGET_ID, result.getContent().get(0).id());
        }
    }

    @Nested
    @DisplayName("getBudgetStatus")
    class GetBudgetStatusTests {
        @Test
        @DisplayName("should return budget status from repository")
        void shouldReturnStatus() {
            CategoryDto cat = CategoryDto.builder().name("Food").build();
            BudgetStatusDto status = new BudgetStatusDto(cat, BigDecimal.TEN, BigDecimal.ONE, BigDecimal.valueOf(9), 0.1);
            when(budgetRepository.findBudgetStatusByUserIdAndMonthAndYear(USER_ID, 3, 2026)).thenReturn(List.of(status));

            List<BudgetStatusDto> result = budgetService.getBudgetStatus(USER_ID, 3, 2026);

            assertEquals(1, result.size());
            assertEquals("Food", result.get(0).category().name());
        }
    }

    @Nested
    @DisplayName("create")
    class CreateTests {
        @Test
        @DisplayName("should throw exception when budget already exists")
        void shouldThrowWhenBudgetExists() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(User.builder().id(USER_ID).build()));
            when(categoryRepository.findById(CATEGORY_ID)).thenReturn(Optional.of(Category.builder().id(CATEGORY_ID).userId(USER_ID).build()));
            when(budgetRepository.findByUserIdAndCategoryIdAndMonthAndYearAndDeletedAtIsNull(
                    USER_ID, CATEGORY_ID, 3, 2026)).thenReturn(Optional.of(Budget.builder().id(1L).build()));

            BudgetCreateRequest request = BudgetCreateRequest.builder().categoryId(CATEGORY_ID).month(3).year(2026).amount(BigDecimal.TEN).build();

            assertThrows(DuplicateBudgetException.class, () -> budgetService.create(USER_ID, request));
            verify(budgetRepository, org.mockito.Mockito.never()).insert(any(BudgetCreateRequest.class));
        }

        @Test
        @DisplayName("should create budget when user and category are valid and owned")
        void shouldCreate() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(User.builder().id(USER_ID).build()));
            when(categoryRepository.findById(CATEGORY_ID)).thenReturn(Optional.of(Category.builder().id(CATEGORY_ID).userId(USER_ID).build()));
            when(budgetRepository.insert(any(BudgetCreateRequest.class))).thenReturn(1);

            BudgetCreateRequest request = BudgetCreateRequest.builder().categoryId(CATEGORY_ID).month(3).year(2026).amount(BigDecimal.TEN).build();

            int result = budgetService.create(USER_ID, request);

            assertEquals(1, result);
            verify(budgetRepository).insert(any(BudgetCreateRequest.class));
        }

        @Test
        @DisplayName("should report a concurrent duplicate on the live budget index with the pre-check message (PF-1009)")
        void shouldTranslateLiveIndexDuplicate() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(User.builder().id(USER_ID).build()));
            when(categoryRepository.findById(CATEGORY_ID)).thenReturn(Optional.of(Category.builder().id(CATEGORY_ID).userId(USER_ID).build()));
            DuplicateKeyException duplicate = new DuplicateKeyException("PreparedStatementCallback; duplicate key",
                    new SQLException("ERROR: duplicate key value violates unique constraint \"uq_budgets_user_category_month_year_live\"", "23505"));
            when(budgetRepository.insert(any(BudgetCreateRequest.class))).thenThrow(duplicate);

            BudgetCreateRequest request = BudgetCreateRequest.builder().categoryId(CATEGORY_ID).month(3).year(2026).amount(BigDecimal.TEN).build();

            DuplicateBudgetException thrown = assertThrows(DuplicateBudgetException.class, () -> budgetService.create(USER_ID, request));
            assertEquals("A budget already exists for this category in the specified month and year.", thrown.getMessage());
            assertSame(duplicate, thrown.getCause());
        }

        @Test
        @DisplayName("should leave a duplicate on any other constraint untranslated (PF-1009)")
        void shouldNotTranslateOtherDuplicate() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(User.builder().id(USER_ID).build()));
            when(categoryRepository.findById(CATEGORY_ID)).thenReturn(Optional.of(Category.builder().id(CATEGORY_ID).userId(USER_ID).build()));
            DuplicateKeyException duplicate = new DuplicateKeyException("PreparedStatementCallback; duplicate key",
                    new SQLException("ERROR: duplicate key value violates unique constraint \"budgets_pkey\"", "23505"));
            when(budgetRepository.insert(any(BudgetCreateRequest.class))).thenThrow(duplicate);

            BudgetCreateRequest request = BudgetCreateRequest.builder().categoryId(CATEGORY_ID).month(3).year(2026).amount(BigDecimal.TEN).build();

            DuplicateKeyException thrown = assertThrows(DuplicateKeyException.class, () -> budgetService.create(USER_ID, request));
            assertSame(duplicate, thrown);
        }

        @Test
        @DisplayName("should leave other integrity errors untranslated (PF-1009)")
        void shouldNotTranslateOtherIntegrityViolation() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(User.builder().id(USER_ID).build()));
            when(categoryRepository.findById(CATEGORY_ID)).thenReturn(Optional.of(Category.builder().id(CATEGORY_ID).userId(USER_ID).build()));
            DataIntegrityViolationException violation = new DataIntegrityViolationException("PreparedStatementCallback; check violation",
                    new SQLException("ERROR: new row for relation \"budgets\" violates check constraint \"budgets_month_check\"", "23514"));
            when(budgetRepository.insert(any(BudgetCreateRequest.class))).thenThrow(violation);

            BudgetCreateRequest request = BudgetCreateRequest.builder().categoryId(CATEGORY_ID).month(3).year(2026).amount(BigDecimal.TEN).build();

            DataIntegrityViolationException thrown = assertThrows(DataIntegrityViolationException.class, () -> budgetService.create(USER_ID, request));
            assertSame(violation, thrown);
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException if user not found")
        void shouldThrowOnUserNotFound() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class, () -> budgetService.create(USER_ID, BudgetCreateRequest.builder().build()));
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException if category not found")
        void shouldThrowOnCategoryNotFound() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(User.builder().build()));
            when(categoryRepository.findById(CATEGORY_ID)).thenReturn(Optional.empty());

            BudgetCreateRequest request = BudgetCreateRequest.builder().categoryId(CATEGORY_ID).build();

            assertThrows(ResourceNotFoundException.class, () -> budgetService.create(USER_ID, request));
        }

        @Test
        @DisplayName("should throw AccessDeniedException if user doesn't own category")
        void shouldThrowOnCategoryAccessDenied() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(User.builder().build()));
            when(categoryRepository.findById(CATEGORY_ID)).thenReturn(Optional.of(Category.builder().id(CATEGORY_ID).userId(999L).build()));

            BudgetCreateRequest request = BudgetCreateRequest.builder().categoryId(CATEGORY_ID).build();

            assertThrows(AccessDeniedException.class, () -> budgetService.create(USER_ID, request));
        }
    }

    @Nested
    @DisplayName("update")
    class UpdateTests {
        @Test
        @DisplayName("should update budget if owned")
        void shouldUpdate() {
            Budget existing = Budget.builder().id(BUDGET_ID).userId(USER_ID).build();
            when(budgetRepository.findById(BUDGET_ID)).thenReturn(Optional.of(existing));
            when(budgetRepository.update(any(BudgetUpdateRequest.class))).thenReturn(1);

            BudgetUpdateRequest request = BudgetUpdateRequest.builder().id(BUDGET_ID).amount(BigDecimal.TEN).build();

            int result = budgetService.update(USER_ID, request);

            assertEquals(1, result);
            verify(budgetRepository).update(any(BudgetUpdateRequest.class));
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException if budget not found")
        void shouldThrowOnNotFound() {
            when(budgetRepository.findById(BUDGET_ID)).thenReturn(Optional.empty());

            BudgetUpdateRequest request = BudgetUpdateRequest.builder().id(BUDGET_ID).build();

            assertThrows(ResourceNotFoundException.class, () -> budgetService.update(USER_ID, request));
        }

        @Test
        @DisplayName("should throw AccessDeniedException if user does not own budget")
        void shouldThrowOnAccessDenied() {
            Budget existing = Budget.builder().id(BUDGET_ID).userId(999L).build();
            when(budgetRepository.findById(BUDGET_ID)).thenReturn(Optional.of(existing));

            BudgetUpdateRequest request = BudgetUpdateRequest.builder().id(BUDGET_ID).build();

            assertThrows(AccessDeniedException.class, () -> budgetService.update(USER_ID, request));
        }
    }

    @Nested
    @DisplayName("delete")
    class DeleteTests {
        @Test
        @DisplayName("should delete budget if owned")
        void shouldDelete() {
            Budget budget = Budget.builder().id(BUDGET_ID).userId(USER_ID).build();
            when(budgetRepository.findById(BUDGET_ID)).thenReturn(Optional.of(budget));

            budgetService.delete(USER_ID, BUDGET_ID);

            verify(budgetRepository).deleteById(BUDGET_ID);
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException if budget not found during delete")
        void shouldThrowOnNotFound() {
            when(budgetRepository.findById(BUDGET_ID)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class, () -> budgetService.delete(USER_ID, BUDGET_ID));
        }

        @Test
        @DisplayName("should throw AccessDeniedException if user does not own budget during delete")
        void shouldThrowOnAccessDenied() {
            Budget budget = Budget.builder().id(BUDGET_ID).userId(999L).build();
            when(budgetRepository.findById(BUDGET_ID)).thenReturn(Optional.of(budget));

            assertThrows(AccessDeniedException.class, () -> budgetService.delete(USER_ID, BUDGET_ID));
        }
    }
}
