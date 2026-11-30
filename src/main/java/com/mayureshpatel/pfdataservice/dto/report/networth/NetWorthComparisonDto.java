package com.mayureshpatel.pfdataservice.dto.report.networth;

import java.math.BigDecimal;
import java.time.LocalDate;

public record NetWorthComparisonDto(String label, LocalDate start, LocalDate end, BigDecimal netWorth,
                                    BigDecimal assets, BigDecimal debts) {
}
