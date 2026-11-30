package com.mayureshpatel.pfdataservice.domain.rule;

import com.mayureshpatel.pfdataservice.domain.category.MatchType;

import java.math.BigDecimal;
import java.util.List;

public interface MatchableRule {

    int MAX_KEYWORDS = 20;

    String MAX_KEYWORDS_MESSAGE = "A rule can have at most 20 keywords.";

    Long getId();

    List<String> getKeywords();

    MatchType getMatchType();

    Integer getPriority();

    BigDecimal getMinAmount();

    BigDecimal getMaxAmount();
}
