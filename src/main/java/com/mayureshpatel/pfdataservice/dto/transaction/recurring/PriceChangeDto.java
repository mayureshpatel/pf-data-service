package com.mayureshpatel.pfdataservice.dto.transaction.recurring;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PriceChangeDto(BigDecimal previousAmount, BigDecimal newAmount, LocalDate since) {
}
