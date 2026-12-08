package com.mayureshpatel.pfdataservice.dto.report.explore;

import java.math.BigDecimal;

public record ExploreRowDto(String key, String label, BigDecimal value, BigDecimal comparisonValue, long count,
                            BigDecimal refunded) {
}
