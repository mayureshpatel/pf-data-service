package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.category.CategoryRule;
import com.mayureshpatel.pfdataservice.domain.category.MatchType;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.dto.category.RuleMatchPreviewDto;
import com.mayureshpatel.pfdataservice.dto.category.RuleMatchPreviewRequest;
import com.mayureshpatel.pfdataservice.dto.category.RuleMatchRowDto;
import com.mayureshpatel.pfdataservice.dto.category.RuleRefDto;
import com.mayureshpatel.pfdataservice.dto.category.RuleVerdict;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.mapper.CategoryDtoMapper;
import com.mayureshpatel.pfdataservice.repository.category.CategoryRuleRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionRepository;
import com.mayureshpatel.pfdataservice.service.categorization.RuleMatcher;
import com.mayureshpatel.pfdataservice.service.categorization.RuleOrdering;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RuleMatchPreviewService {

    public static final int MAX_ROWS = 50;

    private static final long NEW_DRAFT_ID = Long.MAX_VALUE;

    private static final Comparator<RuleMatchRowDto> ROW_ORDER = Comparator
            .comparing(RuleMatchRowDto::verdict)
            .thenComparing(RuleMatchRowDto::date, Comparator.nullsLast(Comparator.<OffsetDateTime>reverseOrder()))
            .thenComparing(RuleMatchRowDto::transactionId, Comparator.nullsLast(Comparator.<Long>reverseOrder()));

    private final CategoryRuleRepository categoryRuleRepository;
    private final TransactionRepository transactionRepository;
    private final RuleMatcher ruleMatcher;

    public RuleMatchPreviewDto preview(Long userId, RuleMatchPreviewRequest request) {
        List<CategoryRule> savedRules = request.ruleId() != null ? ownedRules(userId, request.ruleId()) : null;

        List<String> keywords = nonBlank(request.keywords());
        if (keywords.isEmpty()) {
            return RuleMatchPreviewDto.empty();
        }

        CategoryRule draft = toDraft(request, keywords);
        List<CategoryRule> ranked = RuleOrdering.rank(
                savedRules != null ? savedRules : categoryRuleRepository.findByUserId(userId),
                draft, request.ruleId());

        List<RuleMatchRowDto> matches = transactionRepository.findCandidatesByDescriptionKeywords(userId, keywords)
                .stream()
                .filter(transaction -> matches(transaction, draft))
                .map(transaction -> toRow(transaction, ranked, draft))
                .sorted(ROW_ORDER)
                .toList();

        return new RuleMatchPreviewDto(
                matches.size(),
                count(matches, RuleVerdict.WILL_CATEGORIZE),
                count(matches, RuleVerdict.LOSES_TO_OTHER_RULE),
                count(matches, RuleVerdict.ALREADY_CATEGORIZED),
                matches.size() > MAX_ROWS,
                matches.stream().limit(MAX_ROWS).toList(),
                willCategorizeIds(matches));
    }

    private List<CategoryRule> ownedRules(Long userId, Long ruleId) {
        List<CategoryRule> rules = categoryRuleRepository.findByUserId(userId);
        if (rules.stream().noneMatch(rule -> ruleId.equals(rule.getId()))) {
            throw new ResourceNotFoundException("Rule not found");
        }
        return rules;
    }

    private static CategoryRule toDraft(RuleMatchPreviewRequest request, List<String> keywords) {
        return CategoryRule.builder()
                .id(request.ruleId() != null ? request.ruleId() : NEW_DRAFT_ID)
                .keywords(keywords)
                .matchType(request.matchType() != null ? request.matchType() : MatchType.OR)
                .priority(request.priority() != null ? request.priority() : 0)
                .minAmount(request.minAmount())
                .maxAmount(request.maxAmount())
                .build();
    }

    private RuleMatchRowDto toRow(Transaction transaction, List<CategoryRule> ranked, CategoryRule draft) {
        List<CategoryRule> matching = ranked.stream()
                .filter(rule -> matches(transaction, rule))
                .toList();

        RuleVerdict verdict;
        if (transaction.getCategory() != null) {
            verdict = RuleVerdict.ALREADY_CATEGORIZED;
        } else if (draft.equals(matching.get(0))) {
            verdict = RuleVerdict.WILL_CATEGORIZE;
        } else {
            verdict = RuleVerdict.LOSES_TO_OTHER_RULE;
        }

        List<RuleRefDto> otherRules = matching.stream()
                .filter(rule -> !draft.equals(rule))
                .map(RuleMatchPreviewService::toRef)
                .toList();

        return new RuleMatchRowDto(
                transaction.getId(),
                transaction.getTransactionDate(),
                transaction.getDescription(),
                transaction.getAmount(),
                transaction.getAccount() != null ? transaction.getAccount().getName() : null,
                CategoryDtoMapper.toDto(transaction.getCategory()),
                verdict,
                otherRules);
    }

    private boolean matches(Transaction transaction, CategoryRule rule) {
        return ruleMatcher.matches(transaction.getDescription(), transaction.getAmount(), rule);
    }

    private static RuleRefDto toRef(CategoryRule rule) {
        return new RuleRefDto(
                rule.getId(),
                rule.getKeywords(),
                rule.getCategory() != null ? rule.getCategory().getName() : null,
                rule.getPriority());
    }

    private static List<String> nonBlank(List<String> keywords) {
        if (keywords == null) {
            return List.of();
        }
        return keywords.stream()
                .filter(keyword -> keyword != null && !keyword.isBlank())
                .toList();
    }

    private static List<Long> willCategorizeIds(List<RuleMatchRowDto> matches) {
        return matches.stream()
                .filter(row -> row.verdict() == RuleVerdict.WILL_CATEGORIZE)
                .map(RuleMatchRowDto::transactionId)
                .limit(RuleMatchPreviewDto.MAX_WILL_CATEGORIZE_IDS)
                .toList();
    }

    private static int count(List<RuleMatchRowDto> rows, RuleVerdict verdict) {
        return (int) rows.stream().filter(row -> row.verdict() == verdict).count();
    }
}
