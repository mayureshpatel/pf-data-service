package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.budget.Budget;
import com.mayureshpatel.pfdataservice.domain.category.Category;
import com.mayureshpatel.pfdataservice.dto.budget.BudgetCreateRequest;
import com.mayureshpatel.pfdataservice.dto.budget.BudgetDto;
import com.mayureshpatel.pfdataservice.dto.budget.BudgetStatusDto;
import com.mayureshpatel.pfdataservice.dto.budget.BudgetUpdateRequest;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.mapper.BudgetDtoMapper;
import com.mayureshpatel.pfdataservice.repository.budget.BudgetRepository;
import com.mayureshpatel.pfdataservice.repository.category.CategoryRepository;
import com.mayureshpatel.pfdataservice.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BudgetService {

    private final BudgetRepository budgetRepository;
    private final CategoryRepository categoryRepository;
    private final UserRepository userRepository;

    public List<BudgetDto> getBudgets(Long userId, Integer month, Integer year) {
        return budgetRepository.findByUserIdAndMonthAndYearAndDeletedAtIsNull(userId, month, year)
                .stream()
                .map(BudgetDtoMapper::toDto)
                .toList();
    }

    public Page<BudgetDto> getAllBudgets(Long userId, Pageable pageable) {
        return budgetRepository.findByUserIdAndDeletedAtIsNullOrderByYearDescMonthDesc(userId, pageable)
                .map(BudgetDtoMapper::toDto);
    }

    public List<BudgetStatusDto> getBudgetStatus(Long userId, Integer month, Integer year) {
        return this.budgetRepository.findBudgetStatusByUserIdAndMonthAndYear(userId, month, year);
    }

    @Transactional
    public int create(Long userId, BudgetCreateRequest request) {
        userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Category category = categoryRepository.findById(request.getCategoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));

        if (!category.getUserId().equals(userId)) {
            throw new AccessDeniedException("Access denied to category");
        }

        budgetRepository.findByUserIdAndCategoryIdAndMonthAndYearAndDeletedAtIsNull(
                userId, request.getCategoryId(), request.getMonth(), request.getYear()
        ).ifPresent(b -> {
            throw new IllegalArgumentException("A budget already exists for this category in the specified month and year.");
        });

        BudgetCreateRequest securedRequest = request.toBuilder()
                .userId(userId)
                .build();

        return budgetRepository.insert(securedRequest);
    }

    @Transactional
    public int update(Long userId, BudgetUpdateRequest request) {
        Budget existingBudget = budgetRepository.findById(request.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Budget not found"));

        if (!existingBudget.getUserId().equals(userId)) {
            throw new AccessDeniedException("Access denied");
        }

        return budgetRepository.update(request);
    }

    @Transactional
    public void delete(Long userId, Long budgetId) {
        Budget budget = budgetRepository.findById(budgetId)
                .orElseThrow(() -> new ResourceNotFoundException("Budget not found"));

        if (!budget.getUserId().equals(userId)) {
            throw new AccessDeniedException("Access denied");
        }
        budgetRepository.deleteById(budgetId);
    }
}
