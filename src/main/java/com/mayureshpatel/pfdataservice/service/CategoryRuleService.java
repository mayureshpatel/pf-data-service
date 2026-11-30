package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.TableAudit;
import com.mayureshpatel.pfdataservice.domain.category.Category;
import com.mayureshpatel.pfdataservice.domain.category.CategoryRule;
import com.mayureshpatel.pfdataservice.domain.category.MatchType;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;
import com.mayureshpatel.pfdataservice.domain.user.User;
import com.mayureshpatel.pfdataservice.dto.RuleChangePreviewDto;
import com.mayureshpatel.pfdataservice.dto.category.AppliedCategoryChangeDto;
import com.mayureshpatel.pfdataservice.dto.category.CategoryRuleApplyRequest;
import com.mayureshpatel.pfdataservice.dto.category.CategoryRuleApplyResultDto;
import com.mayureshpatel.pfdataservice.dto.category.CategoryRuleCreateRequest;
import com.mayureshpatel.pfdataservice.dto.category.CategoryRuleDto;
import com.mayureshpatel.pfdataservice.dto.category.CategoryRuleUpdateRequest;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.mapper.CategoryRuleDtoMapper;
import com.mayureshpatel.pfdataservice.repository.category.CategoryRepository;
import com.mayureshpatel.pfdataservice.repository.category.CategoryRuleRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionRepository;
import com.mayureshpatel.pfdataservice.repository.user.UserRepository;
import com.mayureshpatel.pfdataservice.service.categorization.TransactionCategorizer;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CategoryRuleService {

    private final CategoryRuleRepository categoryRuleRepository;
    private final UserRepository userRepository;
    private final TransactionRepository transactionRepository;
    private final TransactionCategorizer categorizer;
    private final CategoryRepository categoryRepository;

    public List<CategoryRuleDto> getRules(Long userId) {
        return categoryRuleRepository.findByUserId(userId).stream()
                .map(CategoryRuleDtoMapper::toDto)
                .toList();
    }

    @Transactional
    public Long createRule(Long userId, CategoryRuleCreateRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Category category = categoryRepository.findById(request.getCategoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));

        if (!category.getUserId().equals(userId)) {
            throw new AccessDeniedException("Access denied to category");
        }

        CategoryRule rule = CategoryRule.builder()
                .user(user)
                .keywords(request.getKeywords())
                .matchType(request.getMatchType() != null ? request.getMatchType() : MatchType.OR)
                .priority(request.getPriority() != null ? request.getPriority() : 0)
                .category(category)
                .minAmount(request.getMinAmount())
                .maxAmount(request.getMaxAmount())
                .audit(TableAudit.insertAudit(user))
                .build();

        return categoryRuleRepository.insertAndReturnId(rule);
    }

    @Transactional
    public int updateRule(Long userId, CategoryRuleUpdateRequest request) {
        CategoryRule rule = categoryRuleRepository.findById(request.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Rule not found"));

        if (!rule.getUser().getId().equals(userId)) {
            throw new AccessDeniedException("You do not own this rule");
        }

        Category category = categoryRepository.findById(request.getCategoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));

        if (!category.getUserId().equals(userId)) {
            throw new AccessDeniedException("Access denied to category");
        }

        CategoryRule updatedRule = rule.toBuilder()
                .keywords(request.getKeywords())
                .matchType(request.getMatchType() != null ? request.getMatchType() : MatchType.OR)
                .category(category)
                .priority(request.getPriority())
                .minAmount(request.getMinAmount())
                .maxAmount(request.getMaxAmount())
                .audit(TableAudit.updateAudit(rule.getUser()))
                .build();

        return categoryRuleRepository.update(updatedRule);
    }

    @Transactional
    public void deleteRule(Long userId, Long ruleId) {
        CategoryRule rule = categoryRuleRepository.findById(ruleId)
                .orElseThrow(() -> new ResourceNotFoundException("Rule not found"));

        if (!rule.getUser().getId().equals(userId)) {
            throw new AccessDeniedException("You do not own this rule");
        }

        categoryRuleRepository.deleteById(ruleId, userId);
    }

    public List<RuleChangePreviewDto> previewApply(Long userId) {
        List<CategoryRule> rules = categoryRuleRepository.findByUserId(userId);
        List<Category> categories = categoryRepository.findByUserId(userId);
        List<Transaction> transactions = transactionRepository.findByUserId(userId);

        Map<Long, Category> categoryMap = categories.stream()
                .collect(Collectors.toMap(
                        Category::getId,
                        category -> category, (categoryA, categoryB) -> categoryA)
                );

        List<RuleChangePreviewDto> previews = new ArrayList<>();
        for (Transaction transaction : transactions) {
            if (transaction.getCategory() != null) {
                continue;
            }

            Long guessedCategory = this.categorizer.guessCategory(transaction, rules, categories);
            if (guessedCategory == null || guessedCategory <= 0) {
                continue;
            }

            Category matchedCategory = categoryMap.get(guessedCategory);
            if (matchedCategory == null) {
                continue;
            }

            previews.add(new RuleChangePreviewDto(
                    transaction.getDescription(),
                    "Uncategorized",
                    matchedCategory.getName()
            ));
        }

        return previews;
    }

    @Transactional
    public int applyRules(Long userId) {
        List<CategoryRule> rules = this.categoryRuleRepository.findByUserId(userId);
        List<Category> categories = this.categoryRepository.findByUserId(userId);
        List<Transaction> transactions = this.transactionRepository.findByUserId(userId);

        Map<Long, Category> categoryMap = categories.stream()
                .collect(Collectors.toMap(
                        Category::getId,
                        category -> category, (categoryA, categoryB) -> categoryA));

        List<Transaction> toUpdate = new ArrayList<>();

        for (Transaction transaction : transactions) {
            if (transaction.getCategory() != null) {
                continue;
            }

            Long guessedCategory = this.categorizer.guessCategory(transaction, rules, categories);
            if (guessedCategory == null || guessedCategory <= 0) {
                continue;
            }

            Category matchedCategory = categoryMap.get(guessedCategory);
            if (matchedCategory == null) {
                continue;
            }

            toUpdate.add(transaction.toBuilder()
                    .category(matchedCategory)
                    .build());
        }

        if (!toUpdate.isEmpty()) {
            this.transactionRepository.updateAll(userId, toUpdate);
        }

        return toUpdate.size();
    }

    @Transactional
    public CategoryRuleApplyResultDto createAndApply(Long userId, CategoryRuleApplyRequest request) {
        List<Long> ids = request.transactionIds().stream().distinct().toList();
        List<Transaction> chosen = transactionRepository.findAllById(userId, ids);
        if (chosen.size() != ids.size()) {
            throw new AccessDeniedException("Access denied to transaction");
        }

        Long categoryId = request.rule().getCategoryId();
        Long ruleId = createRule(userId, request.rule());

        List<Long> skipped = chosen.stream()
                .filter(transaction -> isTransferType(transaction.getType()))
                .map(Transaction::getId)
                .toList();
        List<Transaction> toChange = chosen.stream()
                .filter(transaction -> !isTransferType(transaction.getType()))
                .filter(transaction -> transaction.getCategory() == null
                        || !categoryId.equals(transaction.getCategory().getId()))
                .toList();

        if (!toChange.isEmpty()) {
            transactionRepository.overwriteCategory(userId, categoryId, toChange.stream().map(Transaction::getId).toList());
        }

        List<AppliedCategoryChangeDto> changes = toChange.stream()
                .map(transaction -> new AppliedCategoryChangeDto(transaction.getId(),
                        transaction.getCategory() == null ? null : transaction.getCategory().getId()))
                .toList();
        return new CategoryRuleApplyResultDto(ruleId, categoryId, changes, skipped);
    }

    private static boolean isTransferType(TransactionType type) {
        return type == TransactionType.TRANSFER
                || type == TransactionType.TRANSFER_IN
                || type == TransactionType.TRANSFER_OUT;
    }
}
