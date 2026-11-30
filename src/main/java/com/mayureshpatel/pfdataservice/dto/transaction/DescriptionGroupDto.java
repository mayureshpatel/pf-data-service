package com.mayureshpatel.pfdataservice.dto.transaction;

import java.util.List;

public record DescriptionGroupDto(
        String key,
        String displayName,
        int variantCount,
        long transactionCount,
        List<TransactionDescriptionDto> variants,
        List<String> similarKeys
) {
}
