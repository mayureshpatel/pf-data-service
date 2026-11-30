package com.mayureshpatel.pfdataservice.dto.budget;

import com.mayureshpatel.pfdataservice.dto.category.CategoryDto;
import lombok.Builder;

import java.math.BigDecimal;

@Builder
public record BudgetDto(
        Long id,
        Long userId,
        CategoryDto category,
        BigDecimal amount,
        Integer month,
        Integer year
) {
}

