package com.mayureshpatel.pfdataservice.service.categorization;

import com.mayureshpatel.pfdataservice.domain.rule.MatchableRule;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public final class RuleOrdering {

    private static final Comparator<MatchableRule> ORDER = Comparator
            .comparing(MatchableRule::getPriority, Comparator.nullsFirst(Comparator.<Integer>reverseOrder()))
            .thenComparing(RuleOrdering::keywordLength, Comparator.reverseOrder())
            .thenComparing(MatchableRule::getId, Comparator.nullsLast(Comparator.<Long>naturalOrder()));

    private RuleOrdering() {
    }

    public static <R extends MatchableRule> List<R> rank(List<R> existing, R draft, Long replacesRuleId) {
        List<R> ranked = new ArrayList<>(existing.size() + 1);
        for (R rule : existing) {
            if (replacesRuleId == null || !replacesRuleId.equals(rule.getId())) {
                ranked.add(rule);
            }
        }
        ranked.add(draft);
        ranked.sort(ORDER);
        return ranked;
    }

    public enum Criterion {
        PRIORITY,
        KEYWORD_LENGTH,
        ID
    }

    public static Criterion decidingCriterion(MatchableRule ahead, MatchableRule behind) {
        if (!Objects.equals(ahead.getPriority(), behind.getPriority())) {
            return Criterion.PRIORITY;
        }
        if (keywordLength(ahead) != keywordLength(behind)) {
            return Criterion.KEYWORD_LENGTH;
        }
        return Criterion.ID;
    }

    public static int compare(MatchableRule a, MatchableRule b) {
        return ORDER.compare(a, b);
    }

    private static int keywordLength(MatchableRule rule) {
        if (rule.getKeywords() == null) {
            return 0;
        }
        return rule.getKeywords().stream()
                .mapToInt(keyword -> keyword.codePointCount(0, keyword.length()))
                .sum();
    }
}
