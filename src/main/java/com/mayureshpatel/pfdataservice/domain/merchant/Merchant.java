package com.mayureshpatel.pfdataservice.domain.merchant;

import com.mayureshpatel.pfdataservice.domain.TableAudit;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

import java.util.List;

/**
 * A normalized merchant identity (e.g. "Starbucks"), decoupled from the raw, inconsistently
 * formatted description text a bank's CSV export actually contains (e.g.
 * "SQ *STARBUCKS #4471"). {@link MerchantDescriptionLink} is what maps a specific raw description
 * to one of these; this class only holds the canonical identity itself.
 */
@Getter
@Builder(toBuilder = true)
@ToString
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Merchant {

    @EqualsAndHashCode.Include
    private Long id;
    private Long userId;
    private String name;
    private String city;
    private String state;
    private String postalCode;
    private String country;

    /** how many description links point at this merchant; only populated by the list query, 0 elsewhere. */
    private int linkCount;

    /** how many rules assign this merchant; only populated by the list query (PF-986), 0 elsewhere. */
    private int ruleCount;

    /** how many live transactions use this merchant; only populated by the list query (PF-986), 0 elsewhere. */
    private int transactionCount;

    /**
     * up to three of the user's other merchants whose names this one shares as a whole-word
     * prefix; only populated by the list query (PF-986), {@code null} elsewhere.
     */
    private List<String> similarNames;

    @ToString.Exclude
    private TableAudit audit;
}
