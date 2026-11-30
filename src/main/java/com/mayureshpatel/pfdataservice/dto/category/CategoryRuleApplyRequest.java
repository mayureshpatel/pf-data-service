package com.mayureshpatel.pfdataservice.dto.category;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CategoryRuleApplyRequest(
        @NotNull @Valid CategoryRuleCreateRequest rule,
        @NotNull @Size(max = CategoryRuleApplyRequest.MAX_TRANSACTIONS) List<Long> transactionIds
) {

    public static final int MAX_TRANSACTIONS = 2000;
}
