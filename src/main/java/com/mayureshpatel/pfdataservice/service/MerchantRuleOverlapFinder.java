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

/**
 * Finds where a merchant rule meets another merchant (PF-981): for each transaction the rule
 * matches, the description is resolved the way import would resolve it (an exact link first, then
 * {@link ImportMerchantResolver#firstMatchingRule} over the ranked rules), and when another merchant
 * takes it, or the rule takes it from a rule pointing at another merchant, the description joins a
 * group that says who wins and why, in {@link RuleOrdering}'s own terms.
 *
 * <p>Split out of {@link MerchantRuleMatchPreviewService} (PF-994) once PMD flagged it as a God
 * Class: the preview decides per-transaction verdicts, this class groups overlaps, and the two only
 * share the matched transactions and the ranking. The same split PF-809 made for
 * {@code RecurringSuggestionFinder}.
 */
@Component
@RequiredArgsConstructor
public class MerchantRuleOverlapFinder {

    /** Other-merchant wins first, then the biggest groups, then by merchant name for stability. */
    private static final Comparator<MerchantRuleOverlapDto> OVERLAP_ORDER = Comparator
            .comparing((MerchantRuleOverlapDto overlap) -> overlap.outcome() != MerchantRuleOverlapOutcome.OTHER_WINS)
            .thenComparing(MerchantRuleOverlapDto::transactionCount, Comparator.reverseOrder())
            .thenComparing(MerchantRuleOverlapDto::merchantName, Comparator.nullsLast(Comparator.<String>naturalOrder()));

    private final RuleMatcher ruleMatcher;
    private final ImportMerchantResolver importMerchantResolver;

    /**
     * Groups the matched transactions where the rule meets another merchant. Needs a target
     * merchant: without one there is no "other" merchant to compare with, so it is empty. Groups are
     * per merchant and deciding rule, because the reason belongs to a rule; a merchant reached
     * through two rules appears twice.
     *
     * @param matched     the transactions the rule matches, whatever merchant each has today
     * @param ranked      the saved rules with the rule ranked among them
     * @param rule        the rule being previewed or checked
     * @param target      the merchant the rule points at, or null
     * @param links       every matched description's link, or null when there is no target
     * @param withWins    whether to group the descriptions the rule wins too, or only those it loses
     * @param sampleLimit the most descriptions each group lists
     * @return the overlap groups, other-merchant wins first, then by transaction count
     */
    public List<MerchantRuleOverlapDto> find(List<Transaction> matched, List<MerchantRule> ranked,
                                             MerchantRule rule, Merchant target, Map<String, Merchant> links,
                                             boolean withWins, int sampleLimit) {
        if (target == null || links == null || matched.isEmpty()) {
            return List.of();
        }
        Placement placement = new Placement(ranked, rule, target, links, withWins);
        Map<OverlapKey, OverlapGroup> groups = new LinkedHashMap<>();
        for (Transaction transaction : matched) {
            place(groups, placement, transaction);
        }
        return groups.values().stream()
                .map(overlapGroup -> overlapGroup.toDto(sampleLimit))
                .sorted(OVERLAP_ORDER)
                .toList();
    }

    /**
     * Puts one transaction into the group import's resolution sends it to, if any: an exact link to
     * another merchant, the rule winning against another merchant's rule, or another merchant's
     * rule winning against it.
     *
     * @param groups      the groups built so far, in first-seen order
     * @param placement   what every transaction is compared against
     * @param transaction the matched transaction
     */
    private void place(Map<OverlapKey, OverlapGroup> groups, Placement placement, Transaction transaction) {
        String description = transaction.getDescription();
        Merchant linked = placement.links().get(description);
        if (linked != null) {
            // an exact link beats every rule, the previewed one included
            if (placement.isOther(linked)) {
                group(groups, MerchantRuleOverlapOutcome.OTHER_WINS, MerchantRuleOverlapReason.LINK, linked, null, description);
            }
            return;
        }
        MerchantRule winner = importMerchantResolver.firstMatchingRule(placement.ranked(),
                new ImportMerchantResolver.ImportRow(description, transaction.getAmount()));
        if (winner == null) {
            return;
        }
        if (!placement.rule().equals(winner)) {
            if (placement.isOther(winner.getMerchant())) {
                group(groups, MerchantRuleOverlapOutcome.OTHER_WINS, reason(winner, placement.rule()), winner.getMerchant(), winner, description);
            }
            return;
        }
        MerchantRule rival = placement.withWins() ? strongestRival(placement, transaction) : null;
        if (rival != null) {
            group(groups, MerchantRuleOverlapOutcome.THIS_RULE_WINS, reason(placement.rule(), rival), rival.getMerchant(), rival, description);
        }
    }

    /**
     * The highest-ranked rule, other than the previewed one, that matches the transaction and points
     * at a merchant other than the target: the rule the previewed one beats there. Only the
     * strongest rival is reported, even when rules for several other merchants match.
     *
     * @param placement   what the transaction is compared against
     * @param transaction the transaction the previewed rule won
     * @return the strongest other-merchant rule matching the transaction, or null if none does
     */
    private MerchantRule strongestRival(Placement placement, Transaction transaction) {
        for (MerchantRule rule : placement.ranked()) {
            Merchant merchant = rule.getMerchant();
            if (!placement.rule().equals(rule) && merchant != null && merchant.getId() != null
                    && placement.isOther(merchant)
                    && ruleMatcher.matches(transaction.getDescription(), transaction.getAmount(), rule)) {
                return rule;
            }
        }
        return null;
    }

    /**
     * Translates the ordering step that puts {@code winner} ahead of {@code loser} into a reason.
     *
     * @param winner the rule ranked ahead
     * @param loser  the rule ranked behind it
     * @return the first rule-order key that separates them, as an overlap reason
     */
    static MerchantRuleOverlapReason reason(MerchantRule winner, MerchantRule loser) {
        return switch (RuleOrdering.decidingCriterion(winner, loser)) {
            case PRIORITY -> MerchantRuleOverlapReason.HIGHER_PRIORITY;
            case KEYWORD_LENGTH -> MerchantRuleOverlapReason.LONGER_KEYWORDS;
            case ID -> MerchantRuleOverlapReason.LOWER_ID;
        };
    }

    /**
     * Adds one transaction's description to its overlap group, creating the group on first use.
     *
     * @param groups      the groups built so far, in first-seen order
     * @param outcome     whether the previewed rule or the other merchant takes the transaction
     * @param reason      why the winner wins
     * @param merchant    the other merchant
     * @param rule        the other merchant's deciding rule, or null for a link
     * @param description the transaction's raw description
     */
    private static void group(Map<OverlapKey, OverlapGroup> groups, MerchantRuleOverlapOutcome outcome,
                              MerchantRuleOverlapReason reason, Merchant merchant, MerchantRule rule, String description) {
        OverlapKey key = new OverlapKey(outcome, reason, merchant.getId(), rule != null ? rule.getId() : null);
        groups.computeIfAbsent(key, k -> new OverlapGroup(outcome, reason, merchant, rule)).add(description);
    }

    /**
     * What every matched transaction is compared against while overlaps are found.
     *
     * @param ranked   the saved rules with the previewed rule ranked among them
     * @param rule     the previewed rule
     * @param target   the merchant the previewed rule points at
     * @param links    every matched description's link
     * @param withWins whether the previewed rule's own wins are grouped too
     */
    private record Placement(List<MerchantRule> ranked, MerchantRule rule, Merchant target,
                             Map<String, Merchant> links, boolean withWins) {

        /** Whether a merchant is someone other than the target. */
        private boolean isOther(Merchant merchant) {
            return !target.getId().equals(merchant.getId());
        }
    }

    /**
     * What an overlap group is keyed on: one group per outcome, reason, merchant and rule.
     *
     * @param outcome    whether the previewed rule or the other merchant wins
     * @param reason     why the winner wins
     * @param merchantId the other merchant's id
     * @param ruleId     the other merchant's deciding rule id, or null for a link
     */
    private record OverlapKey(MerchantRuleOverlapOutcome outcome, MerchantRuleOverlapReason reason, Long merchantId, Long ruleId) {
    }

    /** Collects one overlap group's descriptions, counted by folded key, keeping the first spelling seen. */
    private static final class OverlapGroup {
        private final MerchantRuleOverlapOutcome outcome;
        private final MerchantRuleOverlapReason reason;
        private final Merchant merchant;
        private final MerchantRule rule;
        private final Map<String, Integer> countByKey = new LinkedHashMap<>();
        private final Map<String, String> spellingByKey = new LinkedHashMap<>();
        private int transactions;

        /**
         * Starts an empty group.
         *
         * @param outcome  whether the previewed rule or the other merchant wins
         * @param reason   why the winner wins
         * @param merchant the other merchant
         * @param rule     the other merchant's deciding rule, or null for a link
         */
        private OverlapGroup(MerchantRuleOverlapOutcome outcome, MerchantRuleOverlapReason reason, Merchant merchant, MerchantRule rule) {
            this.outcome = outcome;
            this.reason = reason;
            this.merchant = merchant;
            this.rule = rule;
        }

        /**
         * Counts one transaction's description under its folded key.
         *
         * @param description the transaction's raw description
         */
        private void add(String description) {
            String key = DescriptionKeys.fold(description);
            countByKey.merge(key, 1, Integer::sum);
            spellingByKey.putIfAbsent(key, description);
            transactions++;
        }

        /**
         * Builds the group's dto, listing the most frequent descriptions first.
         *
         * @param sampleLimit the most descriptions to list
         * @return the overlap group as a dto
         */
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
