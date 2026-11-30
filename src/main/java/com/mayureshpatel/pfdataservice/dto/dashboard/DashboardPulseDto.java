package com.mayureshpatel.pfdataservice.dto.dashboard;

import lombok.Builder;

import java.math.BigDecimal;

@Builder(toBuilder = true)
public record DashboardPulseDto(
        BigDecimal currentIncome,
        BigDecimal previousIncome,
        BigDecimal currentExpense,
        BigDecimal previousExpense,
        BigDecimal currentSavingsRate,
        BigDecimal previousSavingsRate
) {
}
