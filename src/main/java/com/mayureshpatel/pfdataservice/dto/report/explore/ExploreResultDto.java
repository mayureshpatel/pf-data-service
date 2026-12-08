package com.mayureshpatel.pfdataservice.dto.report.explore;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ExploreResultDto(
        List<ExploreRowDto> rows,
        BigDecimal total,
        BigDecimal refunded,
        long refundCount,
        BigDecimal comparisonTotal,
        long totalCount,
        long excludedCount,
        LocalDate comparisonStart,
        LocalDate comparisonEnd,
        String comparisonLabel,
        boolean inProgress
) {
}
