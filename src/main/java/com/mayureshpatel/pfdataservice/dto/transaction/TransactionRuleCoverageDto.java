package com.mayureshpatel.pfdataservice.dto.transaction;

public record TransactionRuleCoverageDto(
        Long transactionId,
        boolean categoryRuleCovers,
        boolean merchantRuleCovers
) {
}
