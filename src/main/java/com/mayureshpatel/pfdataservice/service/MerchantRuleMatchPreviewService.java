package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.category.MatchType;
import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.domain.merchant.MerchantRule;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleMatchPreviewDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleMatchPreviewRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleMatchRowDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleOverlapDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleOverlapOutcome;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleRefDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleVerdict;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.mapper.MerchantDtoMapper;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantRuleRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionRepository;
import com.mayureshpatel.pfdataservice.service.categorization.RuleMatcher;
import com.mayureshpatel.pfdataservice.service.categorization.RuleOrdering;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MerchantRuleMatchPreviewService {

    public static final int MAX_ROWS = 50;

    private static final long NEW_DRAFT_ID = Long.MAX_VALUE;

    private static final Comparator<MerchantRuleMatchRowDto> ROW_ORDER = Comparator
            .comparing(MerchantRuleMatchRowDto::verdict)
            .thenComparing(MerchantRuleMatchRowDto::date, Comparator.nullsLast(Comparator.<OffsetDateTime>reverseOrder()))
            .thenComparing(MerchantRuleMatchRowDto::transactionId, Comparator.nullsLast(Comparator.<Long>reverseOrder()));

    private final MerchantRuleRepository merchantRuleRepository;
    private final TransactionRepository transactionRepository;
    private final MerchantService merchantService;
    private final RuleMatcher ruleMatcher;
    private final MerchantRuleOverlapFinder overlapFinder;

    public MerchantRuleMatchPreviewDto preview(Long userId, MerchantRuleMatchPreviewRequest request) {
        List<MerchantRule> savedRules = merchantRuleRepository.findByUserId(userId);
        Merchant target = ownedTarget(userId, request, savedRules);

        List<String> keywords = nonBlank(request.keywords());
        if (keywords.isEmpty()) {
            return MerchantRuleMatchPreviewDto.empty(nameOf(target));
        }

        MerchantRule draft = toDraft(request, keywords, target);
        List<MerchantRule> ranked = RuleOrdering.rank(savedRules, draft, request.ruleId());

        List<Transaction> matched = transactionRepository.findCandidatesByDescriptionKeywords(userId, keywords)
                .stream()
                .filter(transaction -> matches(transaction, draft))
                .toList();
        Map<String, Merchant> links = target != null ? linkedMerchants(userId, matched) : null;
        Map<String, Long> linked = verdictLinks(userId, matched, links);

        List<MerchantRuleMatchRowDto> rows = matched.stream()
                .map(transaction -> toRow(transaction, ranked, draft, linked))
                .sorted(ROW_ORDER)
                .toList();

        return new MerchantRuleMatchPreviewDto(
                nameOf(target),
                rows.size(),
                count(rows, MerchantRuleVerdict.WILL_ASSIGN),
                count(rows, MerchantRuleVerdict.LOSES_TO_OTHER_RULE),
                count(rows, MerchantRuleVerdict.ALREADY_HAS_MERCHANT),
                count(rows, MerchantRuleVerdict.LINKED),
                rows.size() > MAX_ROWS,
                rows.stream().limit(MAX_ROWS).toList(),
                willAssignIds(rows),
                overlapFinder.find(matched, ranked, draft, target, links, true, MerchantRuleOverlapDto.MAX_DESCRIPTIONS));
    }

    private Merchant ownedTarget(Long userId, MerchantRuleMatchPreviewRequest request, List<MerchantRule> savedRules) {
        if (request.ruleId() != null && savedRules.stream().noneMatch(rule -> request.ruleId().equals(rule.getId()))) {
            throw new ResourceNotFoundException("Rule not found");
        }
        return request.merchantId() != null
                ? merchantService.requireOwnedMerchant(userId, request.merchantId())
                : null;
    }

    private Map<String, Long> verdictLinks(Long userId, List<Transaction> matched, Map<String, Merchant> links) {
        return links != null ? unassignedLinkIds(matched, links) : linkedDescriptions(userId, matched);
    }

    private static String nameOf(Merchant merchant) {
        return merchant != null ? merchant.getName() : null;
    }

    public Map<Long, List<MerchantRuleOverlapDto>> losses(Long userId, List<MerchantRule> savedRules,
                                                         List<MerchantRule> rules) {
        List<MerchantRule> scoped = rules.stream().filter(MerchantRuleMatchPreviewService::canLose).toList();
        if (scoped.isEmpty()) {
            return Map.of();
        }
        List<MatchedDescription> candidates = MatchedDescription.collapse(
                transactionRepository.findCandidatesByDescriptionKeywords(userId, unionOfKeywords(scoped)));
        Map<Long, List<MatchedDescription>> matchedByRule = new HashMap<>();
        Set<String> descriptions = new LinkedHashSet<>();
        for (MerchantRule rule : scoped) {
            List<MatchedDescription> matched = candidates.stream()
                    .filter(row -> ruleMatcher.matches(row.description(), row.amount(), rule))
                    .toList();
            matchedByRule.put(rule.getId(), matched);
            matched.forEach(row -> descriptions.add(row.description()));
        }
        if (descriptions.isEmpty()) {
            return Map.of();
        }
        Map<String, Merchant> links = merchantService.findMatchingMerchants(userId, List.copyOf(descriptions));
        Map<Long, List<MerchantRuleOverlapDto>> losses = new HashMap<>();
        for (MerchantRule rule : scoped) {
            List<MatchedDescription> matched = matchedByRule.get(rule.getId());
            if (!matched.isEmpty()) {
                losses.put(rule.getId(), overlapFinder.findCollapsed(matched,
                        RuleOrdering.rank(savedRules, rule, rule.getId()), rule, rule.getMerchant(), links,
                        false, MerchantRuleOverlapDto.MAX_LOSS_DESCRIPTIONS));
            }
        }
        return losses;
    }

    private static boolean canLose(MerchantRule rule) {
        Merchant target = rule.getMerchant();
        return target != null && target.getId() != null && !nonBlank(rule.getKeywords()).isEmpty();
    }

    private static List<String> unionOfKeywords(List<MerchantRule> rules) {
        Map<String, String> byFolded = new LinkedHashMap<>();
        rules.forEach(rule -> nonBlank(rule.getKeywords())
                .forEach(keyword -> byFolded.putIfAbsent(keyword.toLowerCase(Locale.ROOT), keyword)));
        return List.copyOf(byFolded.values());
    }

    private Map<String, Merchant> linkedMerchants(Long userId, List<Transaction> matched) {
        List<String> descriptions = matched.stream().map(Transaction::getDescription).distinct().toList();
        return merchantService.findMatchingMerchants(userId, descriptions);
    }

    private static Map<String, Long> unassignedLinkIds(List<Transaction> matched, Map<String, Merchant> links) {
        Map<String, Long> ids = new HashMap<>();
        for (Transaction transaction : matched) {
            Merchant merchant = links.get(transaction.getDescription());
            if (transaction.getMerchant() == null && merchant != null) {
                ids.put(transaction.getDescription(), merchant.getId());
            }
        }
        return ids;
    }

    private static MerchantRule toDraft(MerchantRuleMatchPreviewRequest request, List<String> keywords, Merchant target) {
        return MerchantRule.builder()
                .id(request.ruleId() != null ? request.ruleId() : NEW_DRAFT_ID)
                .keywords(keywords)
                .matchType(request.matchType() != null ? request.matchType() : MatchType.OR)
                .priority(request.priority() != null ? request.priority() : 0)
                .merchant(target)
                .minAmount(request.minAmount())
                .maxAmount(request.maxAmount())
                .build();
    }

    private Map<String, Long> linkedDescriptions(Long userId, List<Transaction> matched) {
        List<String> descriptions = matched.stream()
                .filter(transaction -> transaction.getMerchant() == null)
                .map(Transaction::getDescription)
                .distinct()
                .toList();
        return merchantService.findMatchingMerchantIds(userId, descriptions);
    }

    private MerchantRuleMatchRowDto toRow(Transaction transaction, List<MerchantRule> ranked,
                                          MerchantRule draft, Map<String, Long> linked) {
        List<MerchantRule> matching = ranked.stream()
                .filter(rule -> matches(transaction, rule))
                .toList();

        List<MerchantRuleRefDto> otherRules = matching.stream()
                .filter(rule -> !draft.equals(rule))
                .map(MerchantRuleMatchPreviewService::toRef)
                .toList();

        MerchantRuleVerdict verdict;
        MerchantRuleRefDto winner = null;
        if (transaction.getMerchant() != null) {
            verdict = MerchantRuleVerdict.ALREADY_HAS_MERCHANT;
        } else if (linked.containsKey(transaction.getDescription())) {
            verdict = MerchantRuleVerdict.LINKED;
        } else if (draft.equals(matching.get(0))) {
            verdict = MerchantRuleVerdict.WILL_ASSIGN;
        } else {
            verdict = MerchantRuleVerdict.LOSES_TO_OTHER_RULE;
            winner = toRef(matching.get(0));
        }

        return new MerchantRuleMatchRowDto(
                transaction.getId(),
                transaction.getTransactionDate(),
                transaction.getDescription(),
                transaction.getAmount(),
                transaction.getAccount() != null ? transaction.getAccount().getName() : null,
                MerchantDtoMapper.toDto(transaction.getMerchant()),
                verdict,
                otherRules,
                winner);
    }

    private boolean matches(Transaction transaction, MerchantRule rule) {
        return ruleMatcher.matches(transaction.getDescription(), transaction.getAmount(), rule);
    }

    static MerchantRuleRefDto toRef(MerchantRule rule) {
        return new MerchantRuleRefDto(
                rule.getId(),
                rule.getKeywords(),
                rule.getMerchant() != null ? rule.getMerchant().getName() : null,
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

    private static List<Long> willAssignIds(List<MerchantRuleMatchRowDto> rows) {
        return rows.stream()
                .filter(row -> row.verdict() == MerchantRuleVerdict.WILL_ASSIGN)
                .map(MerchantRuleMatchRowDto::transactionId)
                .limit(MerchantRuleMatchPreviewDto.MAX_WILL_ASSIGN_IDS)
                .toList();
    }

    private static int count(List<MerchantRuleMatchRowDto> rows, MerchantRuleVerdict verdict) {
        return (int) rows.stream().filter(row -> row.verdict() == verdict).count();
    }
}
