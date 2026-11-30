package com.mayureshpatel.pfdataservice.dto.category;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public record RuleMatchRowDto(
        Long transactionId,
        OffsetDateTime date,
        String description,
        BigDecimal amount,
        String accountName,
        CategoryDto currentCategory,
        RuleVerdict verdict,
        List<RuleRefDto> otherRules
) {
}
