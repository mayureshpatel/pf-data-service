package com.mayureshpatel.pfdataservice.dto.report.networth;

import java.math.BigDecimal;

public record NetWorthStoryDto(BigDecimal openingBalance, BigDecimal closingBalance, BigDecimal deposits,
                               BigDecimal withdrawals, BigDecimal interestAndAdjustments) {
}
