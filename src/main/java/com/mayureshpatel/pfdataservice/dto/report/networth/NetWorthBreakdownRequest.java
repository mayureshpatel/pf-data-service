package com.mayureshpatel.pfdataservice.dto.report.networth;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

public record NetWorthBreakdownRequest(
        LocalDate startDate,
        LocalDate endDate,
        NetWorthGroupBy groupBy,
        List<Long> accountIds,
        String typeCode,
        NetWorthCompare compare,
        NetWorthMeasure measure,
        @DateTimeFormat(pattern = "yyyy-MM") YearMonth asOf
) {

    public LocalDate endDateOrDefault(LocalDate today) {
        return endDate == null ? today : endDate;
    }

    public LocalDate startDateOrDefault(LocalDate today) {
        return startDate == null ? endDateOrDefault(today).minusMonths(11).withDayOfMonth(1) : startDate;
    }

    public NetWorthGroupBy groupByOrDefault() {
        return groupBy == null ? NetWorthGroupBy.TYPE : groupBy;
    }

    public NetWorthCompare compareOrDefault() {
        return compare == null ? NetWorthCompare.NONE : compare;
    }

    public NetWorthMeasure measureOrDefault() {
        return measure == null ? NetWorthMeasure.NET_WORTH : measure;
    }

    public List<Long> accountIdsOrEmpty() {
        return accountIds == null ? List.of() : accountIds;
    }
}
