package com.mayureshpatel.pfdataservice.dto.dashboard;

import lombok.Builder;

import java.math.BigDecimal;

@Builder(toBuilder = true)
public record YtdSummaryDto(
        int year,
        BigDecimal totalIncome,
        BigDecimal totalExpense,
        BigDecimal netSavings,
        BigDecimal avgSavingsRate
) {
}
