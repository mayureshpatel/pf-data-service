package com.mayureshpatel.pfdataservice.dto.report.networth;

import java.math.BigDecimal;
import java.time.LocalDate;

public record NetWorthPointDto(LocalDate date, BigDecimal assets, BigDecimal debts, BigDecimal netWorth, boolean partial) {
}
