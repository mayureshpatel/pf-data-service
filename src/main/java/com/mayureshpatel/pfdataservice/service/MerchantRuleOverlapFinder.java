package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.domain.merchant.MerchantRule;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleOverlapDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleOverlapOutcome;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleOverlapReason;
import com.mayureshpatel.pfdataservice.service.categorization.RuleMatcher;
import com.mayureshpatel.pfdataservice.service.categorization.RuleOrdering;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class MerchantRuleOverlapFinder {

    private static final Comparator<MerchantRuleOverlapDto> OVERLAP_ORDER = Comparator
            .comparing((MerchantRuleOverlapDto overlap) -> overlap.outcome() != MerchantRuleOverlapOutcome.OTHER_WINS)
            .thenComparing(MerchantRuleOverlapDto::transactionCount, Comparator.reverseOrder())
            .thenComparing(MerchantRuleOverlapDto::merchantName, Comparator.nullsLast(Comparator.<String>naturalOrder()));

    private final RuleMatcher ruleMatcher;
    private final ImportMerchantResolver importMerchantResolver;

    public List<MerchantRuleOverlapDto> find(List<Transaction> matched, List<MerchantRule> ranked,
                                             MerchantRule rule, Merchant target, Map<String, Merchant> links,
                                             boolean withWins, int sampleLimit) {
        return findCollapsed(MatchedDescription.collapse(matched), ranked, rule, target, links, withWins, sampleLimit);
    }

    public List<MerchantRuleOverlapDto> findCollapsed(List<MatchedDescription> matched, List<MerchantRule> ranked,
                                                      MerchantRule rule, Merchant target, Map<String, Merchant> links,
                                                      boolean withWins, int sampleLimit) {
        if (target == null || links == null || matched.isEmpty()) {
            return List.of();
        }
        Placement placement = new Placement(ranked, rule, target, links, withWins);
        Map<OverlapKey, OverlapGroup> groups = new LinkedHashMap<>();
        for (MatchedDescription row : matched) {
            place(groups, placement, row);
        }
        return groups.values().stream()
                .map(overlapGroup -> overlapGroup.toDto(sampleLimit))
                .sorted(OVERLAP_ORDER)
                .toList();
    }

    private void place(Map<OverlapKey, OverlapGroup> groups, Placement placement, MatchedDescription row) {
        String description = row.description();
        Merchant linked = placement.links().get(description);
        if (linked != null) {
            if (placement.isOther(linked)) {
                group(groups, MerchantRuleOverlapOutcome.OTHER_WINS, MerchantRuleOverlapReason.LINK, linked, null, row);
            }
            return;
        }
        MerchantRule winner = importMerchantResolver.firstMatchingRule(placement.ranked(),
                new ImportMerchantResolver.ImportRow(description, row.amount()));
        if (winner == null) {
            return;
        }
        if (!placement.rule().equals(winner)) {
            if (placement.isOther(winner.getMerchant())) {
                group(groups, MerchantRuleOverlapOutcome.OTHER_WINS, reason(winner, placement.rule()), winner.getMerchant(), winner, row);
            }
            return;
        }
        MerchantRule rival = placement.withWins() ? strongestRival(placement, row) : null;
        if (rival != null) {
            group(groups, MerchantRuleOverlapOutcome.THIS_RULE_WINS, reason(placement.rule(), rival), rival.getMerchant(), rival, row);
        }
    }

    private MerchantRule strongestRival(Placement placement, MatchedDescription row) {
        for (MerchantRule rule : placement.ranked()) {
            Merchant merchant = rule.getMerchant();
            if (!placement.rule().equals(rule) && merchant != null && merchant.getId() != null
                    && placement.isOther(merchant)
                    && ruleMatcher.matches(row.description(), row.amount(), rule)) {
                return rule;
            }
        }
        return null;
    }

    static MerchantRuleOverlapReason reason(MerchantRule winner, MerchantRule loser) {
        return switch (RuleOrdering.decidingCriterion(winner, loser)) {
            case PRIORITY -> MerchantRuleOverlapReason.HIGHER_PRIORITY;
            case KEYWORD_LENGTH -> MerchantRuleOverlapReason.LONGER_KEYWORDS;
            case ID -> MerchantRuleOverlapReason.LOWER_ID;
        };
    }

    private static void group(Map<OverlapKey, OverlapGroup> groups, MerchantRuleOverlapOutcome outcome,
                              MerchantRuleOverlapReason reason, Merchant merchant, MerchantRule rule, MatchedDescription row) {
        OverlapKey key = new OverlapKey(outcome, reason, merchant.getId(), rule != null ? rule.getId() : null);
        groups.computeIfAbsent(key, k -> new OverlapGroup(outcome, reason, merchant, rule))
                .add(row.description(), row.transactionCount());
    }

    private record Placement(List<MerchantRule> ranked, MerchantRule rule, Merchant target,
                             Map<String, Merchant> links, boolean withWins) {

        private boolean isOther(Merchant merchant) {
            return !target.getId().equals(merchant.getId());
        }
    }

    private record OverlapKey(MerchantRuleOverlapOutcome outcome, MerchantRuleOverlapReason reason, Long merchantId, Long ruleId) {
    }

    private static final class OverlapGroup {
        private final MerchantRuleOverlapOutcome outcome;
        private final MerchantRuleOverlapReason reason;
        private final Merchant merchant;
        private final MerchantRule rule;
        private final Map<String, Integer> countByKey = new LinkedHashMap<>();
        private final Map<String, String> spellingByKey = new LinkedHashMap<>();
        private int transactions;

        private OverlapGroup(MerchantRuleOverlapOutcome outcome, MerchantRuleOverlapReason reason, Merchant merchant, MerchantRule rule) {
            this.outcome = outcome;
            this.reason = reason;
            this.merchant = merchant;
            this.rule = rule;
        }

        private void add(String description, int count) {
            String key = DescriptionKeys.fold(description);
            countByKey.merge(key, count, Integer::sum);
            spellingByKey.putIfAbsent(key, description);
            transactions += count;
        }

        private MerchantRuleOverlapDto toDto(int sampleLimit) {
            List<String> samples = countByKey.entrySet().stream()
                    .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                    .limit(sampleLimit)
                    .map(entry -> spellingByKey.get(entry.getKey()))
                    .toList();
            return new MerchantRuleOverlapDto(outcome, reason, merchant.getId(), merchant.getName(),
                    rule != null ? MerchantRuleMatchPreviewService.toRef(rule) : null, countByKey.size(), transactions, samples);
        }
    }
}
