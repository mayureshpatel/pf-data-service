package com.mayureshpatel.pfdataservice.domain.merchant;

import com.mayureshpatel.pfdataservice.domain.TableAudit;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

import java.util.List;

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

    private int linkCount;

    private int ruleCount;

    private int transactionCount;

    private List<String> similarNames;

    @ToString.Exclude
    private TableAudit audit;
}
