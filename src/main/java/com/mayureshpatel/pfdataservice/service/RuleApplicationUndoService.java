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

/**
 * Undoes a rule the ledger just created and applied (PF-922): puts each changed transaction's
 * previous category and/or merchant back and deletes the rule(s) the apply created, as one
 * all-or-nothing step.
 *
 * <p>The request is the create-and-apply result sent back as it was, which carries the value the
 * apply set. A transaction is restored only if it still has that value, checked here and again in
 * the update's own {@code where} clause, so a row changed since (by the owner, an import or anything
 * else) is left alone and reported rather than overwritten. Everything is scoped to the user: a
 * transaction that is not theirs is reported as skipped, and a rule that is not theirs, or that no
 * longer exists, is simply not deleted (the response says whether each rule was deleted).
 *
 * <p>The previous category or merchant comes from the request too, so it is trusted only when it is
 * none or one of the user's own (PF-990); a row whose previous value is someone else's, or no longer
 * exists, is skipped and reported like a row changed since.
 *
 * <p>The counts come from what the restore updates actually changed (PF-1007): a row that passes the
 * check here but is refused by the update's own guards, because it changed or its previous value was
 * deleted in between, is reported as skipped rather than restored.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RuleApplicationUndoService {

    private final CategoryRepository categoryRepository;
    private final CategoryRuleRepository categoryRuleRepository;
    private final MerchantRepository merchantRepository;
    private final MerchantRuleRepository merchantRuleRepository;
    private final TransactionRepository transactionRepository;

    /**
     * Undoes the given create-and-apply result(s).
     *
     * @param userId  the signed-in user
     * @param request the category and/or merchant result to undo
     * @return how many distinct transactions were restored, which were skipped, and which rules were deleted
     */
    @Transactional
    public RuleApplicationUndoResultDto undo(Long userId, RuleApplicationUndoRequest request) {
        Set<Long> restored = new LinkedHashSet<>();
        Set<Long> skipped = new LinkedHashSet<>();
        boolean categoryRuleDeleted = request.category() != null && undoCategory(userId, request.category(), restored, skipped);
        boolean merchantRuleDeleted = request.merchant() != null && undoMerchant(userId, request.merchant(), restored, skipped);

        // a row put back for one kind of rule is not "skipped" just because the other kind left it alone
        skipped.removeAll(restored);
        return new RuleApplicationUndoResultDto(restored.size(), List.copyOf(skipped), categoryRuleDeleted, merchantRuleDeleted);
    }

    /** Restores the categories an apply changed, then deletes its rule; true if the rule was deleted. */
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

    /** Restores the merchants an apply changed, then deletes its rule; true if the rule was deleted. */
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

    /**
     * Sorts the rows a restore update was asked to change by what it really did (PF-1007): the java
     * check runs on a snapshot, so the update's own guards can still refuse a row that changed, or
     * whose previous value was deleted, in between. Only the ids the update returned count as restored.
     *
     * @param planned  the ids the update was asked to restore
     * @param updated  the ids it actually restored
     * @param restored collects the restored ids
     * @param skipped  collects the planned ids the update left alone
     */
    private static void sortByOutcome(List<Long> planned, List<Long> updated, Set<Long> restored, Set<Long> skipped) {
        Set<Long> done = new HashSet<>(updated);
        for (Long id : planned) {
            (done.contains(id) ? restored : skipped).add(id);
        }
    }

    /**
     * The previous categories named in the changes that are the user's own (PF-990). Categories are
     * per user and few, so the user's whole list is read rather than a lookup by id.
     *
     * @param userId  the signed-in user
     * @param changes the changes the request asks to undo
     * @return the user's category ids; empty when every previous category is none
     */
    private Set<Long> ownedCategoryIds(Long userId, List<AppliedCategoryChangeDto> changes) {
        if (changes.stream().map(AppliedCategoryChangeDto::previousCategoryId).allMatch(Objects::isNull)) {
            return Set.of();
        }
        return categoryRepository.findByUserId(userId).stream().map(Category::getId).collect(Collectors.toSet());
    }

    /**
     * The previous merchants named in the changes that are the user's own (PF-990).
     *
     * @param userId  the signed-in user
     * @param changes the changes the request asks to undo
     * @return the user's merchant ids among the previous ones
     */
    private Set<Long> ownedMerchantIds(Long userId, List<AppliedMerchantChangeDto> changes) {
        Set<Long> previous = changes.stream().map(AppliedMerchantChangeDto::previousMerchantId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        return merchantRepository.findByIdsAndUserId(previous, userId).stream().map(Merchant::getId).collect(Collectors.toSet());
    }

    /**
     * Whether a previous value may be put back: none, or one of the user's own.
     *
     * @param previousId the previous category or merchant id from the request, or null for none
     * @param owned      the user's own ids among the request's previous ones
     * @return true if restoring {@code previousId} cannot point the row at someone else's data
     */
    private static boolean restorable(Long previousId, Set<Long> owned) {
        return previousId == null || owned.contains(previousId);
    }

    /** The user's own transactions among the ids, by id; ids that are not theirs are absent. */
    private Map<Long, Transaction> loadOwned(Long userId, List<Long> ids) {
        return transactionRepository.findAllById(userId, ids).stream()
                .collect(Collectors.toMap(Transaction::getId, Function.identity()));
    }

    /** Deletes the category rule if it exists and is the user's (the delete is user-scoped in sql); false otherwise. */
    private boolean deleteOwnedCategoryRule(Long userId, Long ruleId) {
        return ruleId != null && categoryRuleRepository.deleteById(ruleId, userId) > 0;
    }

    /** Deletes the merchant rule if it exists and is the user's (the delete is user-scoped in sql); false otherwise. */
    private boolean deleteOwnedMerchantRule(Long userId, Long ruleId) {
        return ruleId != null && merchantRuleRepository.deleteById(ruleId, userId) > 0;
    }
}
