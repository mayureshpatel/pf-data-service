package com.mayureshpatel.pfdataservice.domain.merchant;

import com.mayureshpatel.pfdataservice.domain.TableAudit;
import com.mayureshpatel.pfdataservice.domain.category.MatchType;
import com.mayureshpatel.pfdataservice.domain.rule.MatchableRule;
import com.mayureshpatel.pfdataservice.domain.user.User;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

import java.math.BigDecimal;
import java.util.List;

@Getter
@Builder(toBuilder = true)
@ToString
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class MerchantRule implements MatchableRule {

    @EqualsAndHashCode.Include
    private Long id;
    private User user;

    private List<String> keywords;

    private MatchType matchType;

    private Integer priority;
    private Merchant merchant;

    private BigDecimal minAmount;
    private BigDecimal maxAmount;

    @ToString.Exclude
    private TableAudit audit;
}
