package com.mayureshpatel.pfdataservice.domain.currency;

import com.mayureshpatel.pfdataservice.domain.TableAudit;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

@Getter
@Builder(toBuilder = true)
@ToString
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Currency {

    @EqualsAndHashCode.Include
    private String code;
    private String name;
    private String symbol;
    private boolean active;

    @ToString.Exclude
    private TableAudit audit;
}
