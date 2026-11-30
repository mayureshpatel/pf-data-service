package com.mayureshpatel.pfdataservice.domain.transaction;

import java.math.BigDecimal;
import java.time.LocalDate;

public record RecurringCharge(LocalDate date, BigDecimal amount) {
}
