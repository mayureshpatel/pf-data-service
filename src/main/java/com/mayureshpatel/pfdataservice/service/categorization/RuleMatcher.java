package com.mayureshpatel.pfdataservice.service.categorization;

import com.mayureshpatel.pfdataservice.domain.category.MatchType;
import com.mayureshpatel.pfdataservice.domain.rule.MatchableRule;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Locale;

@Component
public class RuleMatcher {

    public boolean matches(String description, BigDecimal amount, MatchableRule rule) {
        return description != null
                && matchesKeywords(description, rule)
                && matchesAmountRange(amount, rule);
    }

    private boolean matchesKeywords(String description, MatchableRule rule) {
        if (rule.getKeywords() == null || rule.getKeywords().isEmpty()) {
            return false;
        }

        String lowerDescription = description.toLowerCase(Locale.ROOT);
        if (rule.getMatchType() == MatchType.AND) {
            return rule.getKeywords().stream().allMatch(keyword -> lowerDescription.contains(keyword.toLowerCase(Locale.ROOT)));
        }
        return rule.getKeywords().stream().anyMatch(keyword -> lowerDescription.contains(keyword.toLowerCase(Locale.ROOT)));
    }

    private boolean matchesAmountRange(BigDecimal amount, MatchableRule rule) {
        if (rule.getMinAmount() == null && rule.getMaxAmount() == null) {
            return true;
        }
        if (amount == null) {
            return false;
        }

        BigDecimal magnitude = amount.abs();
        if (rule.getMinAmount() != null && magnitude.compareTo(rule.getMinAmount()) < 0) {
            return false;
        }
        return rule.getMaxAmount() == null || magnitude.compareTo(rule.getMaxAmount()) <= 0;
    }
}
