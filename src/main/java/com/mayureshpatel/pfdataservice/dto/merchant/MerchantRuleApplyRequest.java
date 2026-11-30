package com.mayureshpatel.pfdataservice.dto.merchant;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record MerchantRuleApplyRequest(
        @NotNull @Valid MerchantRuleApplyRule rule,
        @NotNull @Size(max = MerchantRuleApplyRequest.MAX_TRANSACTIONS) List<Long> transactionIds
) {

    public static final int MAX_TRANSACTIONS = 2000;
}
