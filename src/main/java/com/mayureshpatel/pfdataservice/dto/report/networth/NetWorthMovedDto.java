package com.mayureshpatel.pfdataservice.dto.report.networth;

import java.math.BigDecimal;

public record NetWorthMovedDto(BigDecimal change, BigDecimal saved, BigDecimal other) {
}
