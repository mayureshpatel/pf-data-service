package com.mayureshpatel.pfdataservice.domain.merchant;

/**
 * The merchant list's work filters (PF-986), one at a time: the merchants that still need a
 * description link or a rule, or whose names look like another merchant's so they're checked on
 * purpose rather than merged by accident. Each value carries the condition it adds to the list
 * query, written against that query's own computed columns, so the SQL never takes the filter as
 * text from the request.
 */
public enum MerchantListFilter {

    /** merchants no description is linked to yet. */
    NO_LINKS("link_count = 0"),

    /** merchants no rule assigns yet. */
    NO_RULES("rule_count = 0"),

    /** merchants whose name another of the user's merchants shares as a whole-word prefix. */
    SIMILAR_NAMES("cardinality(similar_names) > 0");

    private final String condition;

    MerchantListFilter(String condition) {
        this.condition = condition;
    }

    /**
     * @return the sql condition this filter adds, over the list query's computed columns
     */
    public String condition() {
        return condition;
    }
}
