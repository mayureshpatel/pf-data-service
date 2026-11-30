package com.mayureshpatel.pfdataservice.dto.report.networth;

import java.math.BigDecimal;
import java.util.List;

public record NetWorthGroupDto(String key, String label, String kind, String typeCode, int accountCount,
                               BigDecimal balance, BigDecimal previousBalance, BigDecimal comparisonBalance,
                               List<BigDecimal> series, NetWorthStoryDto story) {
}
