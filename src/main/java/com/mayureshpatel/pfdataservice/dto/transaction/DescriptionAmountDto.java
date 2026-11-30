package com.mayureshpatel.pfdataservice.dto.transaction;

import java.math.BigDecimal;

public record DescriptionAmountDto(String description, BigDecimal amount) {
}
