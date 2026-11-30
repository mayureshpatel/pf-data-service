package com.mayureshpatel.pfdataservice.dto.report.networth;

import java.math.BigDecimal;

public record NetWorthSummaryDto(BigDecimal netWorth, BigDecimal assets, BigDecimal debts, BigDecimal liquidCash,
                                 BigDecimal averageMonthlySpending, BigDecimal monthsCovered) {
}
