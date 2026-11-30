package com.mayureshpatel.pfdataservice.dto.transaction;

public record TransactionDescriptionDto(
        String description,
        long transactionCount,
        Long merchantId,
        String merchantName
) {
}
