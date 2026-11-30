package com.mayureshpatel.pfdataservice.dto.report.explore;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ExploreTrendDto(List<Bucket> current, List<Bucket> comparison, TrendGranularity granularity) {

    public record Bucket(LocalDate start, BigDecimal value, boolean partial) {
    }
}
