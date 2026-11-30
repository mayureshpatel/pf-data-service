package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.category.Category;
import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.dto.category.AppliedCategoryChangeDto;
import com.mayureshpatel.pfdataservice.dto.category.CategoryRuleApplyResultDto;
import com.mayureshpatel.pfdataservice.dto.merchant.AppliedMerchantChangeDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleApplyResultDto;
import com.mayureshpatel.pfdataservice.dto.rule.RuleApplicationUndoRequest;
import com.mayureshpatel.pfdataservice.dto.rule.RuleApplicationUndoResultDto;
import com.mayureshpatel.pfdataservice.repository.category.CategoryRepository;
import com.mayureshpatel.pfdataservice.repository.category.CategoryRuleRepository;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantRepository;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantRuleRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RuleApplicationUndoService {

    private final CategoryRepository categoryRepository;
    private final CategoryRuleRepository categoryRuleRepository;
    private final MerchantRepository merchantRepository;
    private final MerchantRuleRepository merchantRuleRepository;
    private final TransactionRepository transactionRepository;

    @Transactional
    public RuleApplicationUndoResultDto undo(Long userId, RuleApplicationUndoRequest request) {
        Set<Long> restored = new LinkedHashSet<>();
        Set<Long> skipped = new LinkedHashSet<>();
        boolean categoryRuleDeleted = request.category() != null && undoCategory(userId, request.category(), restored, skipped);
        boolean merchantRuleDeleted = request.merchant() != null && undoMerchant(userId, request.merchant(), restored, skipped);

        skipped.removeAll(restored);
        return new RuleApplicationUndoResultDto(restored.size(), List.copyOf(skipped), categoryRuleDeleted, merchantRuleDeleted);
    }

    private boolean undoCategory(Long userId, CategoryRuleApplyResultDto result, Set<Long> restored, Set<Long> skipped) {
        List<AppliedCategoryChangeDto> changes = result.changes() == null ? List.of() : result.changes();
        Map<Long, Transaction> current = loadOwned(userId, changes.stream().map(AppliedCategoryChangeDto::transactionId).toList());

        Set<Long> ownedPrevious = ownedCategoryIds(userId, changes);
        Map<Long, List<Long>> idsByPreviousCategory = new LinkedHashMap<>();
        for (AppliedCategoryChangeDto change : changes) {
            Transaction transaction = current.get(change.transactionId());
            boolean untouchedSince = transaction != null && transaction.getCategory() != null
                    && transaction.getCategory().getId().equals(result.categoryId());
            if (untouchedSince && restorable(change.previousCategoryId(), ownedPrevious)) {
                idsByPreviousCategory.computeIfAbsent(change.previousCategoryId(), key -> new ArrayList<>()).add(change.transactionId());
            } else {
                skipped.add(change.transactionId());
            }
        }
        idsByPreviousCategory.forEach((previous, ids) ->
                sortByOutcome(ids, transactionRepository.restoreCategory(userId, result.categoryId(), previous, ids), restored, skipped));
        return deleteOwnedCategoryRule(userId, result.ruleId());
    }

    private boolean undoMerchant(Long userId, MerchantRuleApplyResultDto result, Set<Long> restored, Set<Long> skipped) {
        List<AppliedMerchantChangeDto> changes = result.changes() == null ? List.of() : result.changes();
        Map<Long, Transaction> current = loadOwned(userId, changes.stream().map(AppliedMerchantChangeDto::transactionId).toList());

        Set<Long> ownedPrevious = ownedMerchantIds(userId, changes);
        Map<Long, List<Long>> idsByPreviousMerchant = new LinkedHashMap<>();
        for (AppliedMerchantChangeDto change : changes) {
            Transaction transaction = current.get(change.transactionId());
            boolean untouchedSince = transaction != null && transaction.getMerchant() != null
                    && transaction.getMerchant().getId().equals(result.merchantId());
            if (untouchedSince && restorable(change.previousMerchantId(), ownedPrevious)) {
                idsByPreviousMerchant.computeIfAbsent(change.previousMerchantId(), key -> new ArrayList<>()).add(change.transactionId());
            } else {
                skipped.add(change.transactionId());
            }
        }
        idsByPreviousMerchant.forEach((previous, ids) ->
                sortByOutcome(ids, transactionRepository.restoreMerchant(userId, result.merchantId(), previous, ids), restored, skipped));
        return deleteOwnedMerchantRule(userId, result.ruleId());
    }

    private static void sortByOutcome(List<Long> planned, List<Long> updated, Set<Long> restored, Set<Long> skipped) {
        Set<Long> done = new HashSet<>(updated);
        for (Long id : planned) {
            (done.contains(id) ? restored : skipped).add(id);
        }
    }

    private Set<Long> ownedCategoryIds(Long userId, List<AppliedCategoryChangeDto> changes) {
        if (changes.stream().map(AppliedCategoryChangeDto::previousCategoryId).allMatch(Objects::isNull)) {
            return Set.of();
        }
        return categoryRepository.findByUserId(userId).stream().map(Category::getId).collect(Collectors.toSet());
    }

    private Set<Long> ownedMerchantIds(Long userId, List<AppliedMerchantChangeDto> changes) {
        Set<Long> previous = changes.stream().map(AppliedMerchantChangeDto::previousMerchantId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        return merchantRepository.findByIdsAndUserId(previous, userId).stream().map(Merchant::getId).collect(Collectors.toSet());
    }

    private static boolean restorable(Long previousId, Set<Long> owned) {
        return previousId == null || owned.contains(previousId);
    }

    private Map<Long, Transaction> loadOwned(Long userId, List<Long> ids) {
        return transactionRepository.findAllById(userId, ids).stream()
                .collect(Collectors.toMap(Transaction::getId, Function.identity()));
    }

    private boolean deleteOwnedCategoryRule(Long userId, Long ruleId) {
        return ruleId != null && categoryRuleRepository.deleteById(ruleId, userId) > 0;
    }

    private boolean deleteOwnedMerchantRule(Long userId, Long ruleId) {
        return ruleId != null && merchantRuleRepository.deleteById(ruleId, userId) > 0;
    }
}
