package com.mayureshpatel.pfdataservice.domain.merchant;

public enum MerchantListFilter {

    NO_LINKS("link_count = 0"),

    NO_RULES("rule_count = 0"),

    SIMILAR_NAMES("cardinality(similar_names) > 0");

    private final String condition;

    MerchantListFilter(String condition) {
        this.condition = condition;
    }

    public String condition() {
        return condition;
    }
}
