package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.dto.report.explore.DateWindow;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreCompare;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreFilter;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreGroupBy;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreMeasure;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreResultDto;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreRowDto;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreSide;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreTransactionDto;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreTrendDto;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreTrendDto.Bucket;
import com.mayureshpatel.pfdataservice.dto.report.explore.TrendGranularity;
import com.mayureshpatel.pfdataservice.repository.transaction.ExploreRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.ExploreRepository.ExploreRowData;
import com.mayureshpatel.pfdataservice.service.ExploreRanges.ResolvedRanges;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ExploreService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final String EXPENSE = "EXPENSE";
    private static final String INCOME = "INCOME";
    private static final String REFUND = "REFUND";
    private static final ExploreRowData EMPTY = new ExploreRowData(null, "", BigDecimal.ZERO, BigDecimal.ZERO, 0, 0);

    private final ExploreRepository repository;

    public ExploreResultDto explore(Long userId, ExploreMeasure measure, ExploreSide side, ExploreGroupBy groupBy,
                                    LocalDate startDate, LocalDate endDate, ExploreCompare compare, ExploreFilter filter) {
        return explore(userId, measure, side, groupBy, startDate, endDate, compare, filter, LocalDate.now(ZoneOffset.UTC));
    }

    public ExploreResultDto explore(Long userId, ExploreMeasure measure, ExploreSide side, ExploreGroupBy groupBy,
                                    LocalDate startDate, LocalDate endDate, ExploreCompare compare, ExploreFilter filter, LocalDate today) {
        requireTimeGroupingIfTimeOnly(measure, groupBy);
        ExploreRangeValidator.validate(startDate, endDate, today);
        ExploreGroupBy unit = groupBy == ExploreGroupBy.MONTH || groupBy == ExploreGroupBy.WEEK ? groupBy : null;
        ResolvedRanges ranges = ExploreRanges.resolve(startDate, endDate, compare, today, unit);
        List<ExploreRowData> current = repository.findGroups(userId, groupBy, filter, ranges.current());
        DateWindow comparisonWindow = ranges.comparison();
        List<ExploreRowData> earlier = comparisonWindow == null ? List.of() : repository.findGroups(userId, groupBy, filter, comparisonWindow);

        ExploreRowData total = totalOf(userId, groupBy, filter, ranges.current(), current);
        ExploreRowData earlierTotal = comparisonWindow == null ? null : totalOf(userId, groupBy, filter, comparisonWindow, earlier);
        long days = ChronoUnit.DAYS.between(ranges.current().start(), ranges.current().end());

        int unitBuckets = unit == null ? 0 : bucketCount(unit, ranges.current());
        List<ExploreRowDto> rows = buildRows(measure, side, groupBy, compare, days, unitBuckets, current, earlier, comparisonWindow != null);
        return new ExploreResultDto(
                rows,
                ExploreMeasures.value(measure, side, total),
                ExploreMeasures.refunded(measure, total),
                ExploreMeasures.refundCount(measure, total),
                earlierTotal == null ? null : ExploreMeasures.value(measure, side, earlierTotal),
                ExploreMeasures.count(measure, side, total),
                repository.countExcluded(userId, filter, ranges.current()),
                comparisonDay(comparisonWindow, true),
                comparisonDay(comparisonWindow, false),
                ranges.comparisonLabel(),
                ranges.inProgress());
    }

    private static void requireTimeGroupingIfTimeOnly(ExploreMeasure measure, ExploreGroupBy groupBy) {
        if (measure.timeOnly() && !groupBy.isTime()) {
            throw new IllegalArgumentException(measure + " can only be grouped by time (month, week or day), not by " + groupBy);
        }
    }

    private static LocalDate comparisonDay(DateWindow window, boolean first) {
        if (window == null) {
            return null;
        }
        return first ? window.start().toLocalDate() : window.end().minusDays(1).toLocalDate();
    }

    public ExploreTrendDto trend(Long userId, ExploreMeasure measure, ExploreSide side, LocalDate startDate, LocalDate endDate,
                                 ExploreCompare compare, ExploreFilter filter) {
        return trend(userId, measure, side, startDate, endDate, compare, filter, LocalDate.now(ZoneOffset.UTC));
    }

    public ExploreTrendDto trend(Long userId, ExploreMeasure measure, ExploreSide side, LocalDate startDate, LocalDate endDate,
                                 ExploreCompare compare, ExploreFilter filter, LocalDate today) {
        ExploreRangeValidator.validate(startDate, endDate, today);
        DateWindow shown = ExploreRanges.resolve(startDate, endDate, ExploreCompare.NONE, today).current();
        LocalDate first = shown.start().toLocalDate();
        LocalDate last = shown.end().minusDays(1).toLocalDate();
        if (last.isBefore(first)) {
            return new ExploreTrendDto(List.of(), List.of(), TrendGranularity.DAY);
        }
        ExploreGroupBy granularity = ExploreBuckets.granularityFor(ChronoUnit.DAYS.between(first, last) + 1);
        int count = ExploreBuckets.count(granularity, first, last);
        ResolvedRanges ranges = ExploreRanges.resolve(startDate, endDate, compare, today, granularity);

        List<Bucket> current = buckets(userId, measure, side, granularity, filter, ranges.current(), count, ranges.inProgress());
        DateWindow comparisonWindow = ranges.comparison();
        List<Bucket> earlier = comparisonWindow == null
                ? List.of()
                : buckets(userId, measure, side, granularity, filter, comparisonWindow, count, false);
        return new ExploreTrendDto(current, earlier, TrendGranularity.of(granularity));
    }

    public Page<ExploreTransactionDto> transactions(Long userId, ExploreMeasure measure, ExploreSide side, LocalDate startDate,
                                                    LocalDate endDate, ExploreFilter filter, int page, int size) {
        return transactions(userId, measure, side, startDate, endDate, filter, page, size, LocalDate.now(ZoneOffset.UTC));
    }

    public Page<ExploreTransactionDto> transactions(Long userId, ExploreMeasure measure, ExploreSide side, LocalDate startDate,
                                                    LocalDate endDate, ExploreFilter filter, int page, int size, LocalDate today) {
        ExploreRangeValidator.validate(startDate, endDate, today);
        DateWindow window = ExploreRanges.resolve(startDate, endDate, ExploreCompare.NONE, today).current();
        PageRequest pageRequest = PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, MAX_PAGE_SIZE)));
        return repository.findTransactions(userId, filter, window, typesFor(measure, side), pageRequest);
    }

    private static List<String> typesFor(ExploreMeasure measure, ExploreSide side) {
        return switch (measure) {
            case SPENDING -> List.of(EXPENSE, REFUND);
            case INCOME -> List.of(INCOME);
            case NET, SAVINGS_RATE -> List.of(EXPENSE, REFUND, INCOME);
            case COUNT, AVERAGE -> side == ExploreSide.INCOME ? List.of(INCOME) : List.of(EXPENSE, REFUND);
        };
    }

    private List<Bucket> buckets(Long userId, ExploreMeasure measure, ExploreSide side, ExploreGroupBy granularity, ExploreFilter filter,
                                 DateWindow window, int count, boolean lastIsPartial) {
        Map<String, ExploreRowData> byStart = new HashMap<>();
        repository.findGroups(userId, granularity, filter, window).forEach(row -> byStart.put(row.key(), row));
        LocalDate first = ExploreBuckets.bucketStart(granularity, window.start().toLocalDate());

        List<Bucket> buckets = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            LocalDate start = ExploreBuckets.advance(granularity, first, i);
            ExploreRowData data = byStart.getOrDefault(start.toString(), EMPTY);
            buckets.add(new Bucket(start, ExploreMeasures.value(measure, side, data), lastIsPartial && i == count - 1));
        }
        return buckets;
    }

    private ExploreRowData totalOf(Long userId, ExploreGroupBy groupBy, ExploreFilter filter, DateWindow window, List<ExploreRowData> rows) {
        if (groupBy == ExploreGroupBy.TAG) {
            return ExploreMeasures.sum(repository.findGroups(userId, ExploreGroupBy.ACCOUNT, filter, window));
        }
        return ExploreMeasures.sum(rows);
    }

    private List<ExploreRowDto> buildRows(ExploreMeasure measure, ExploreSide side, ExploreGroupBy groupBy, ExploreCompare compare, long days,
                                          int unitBuckets, List<ExploreRowData> current, List<ExploreRowData> earlier, boolean comparing) {
        Map<String, ExploreRowData> earlierByKey = new HashMap<>();
        earlier.forEach(row -> earlierByKey.put(row.key(), row));

        List<ExploreRowDto> rows = new ArrayList<>();
        Set<String> matched = new HashSet<>();
        for (ExploreRowData row : current) {
            if (!ExploreMeasures.hasActivity(measure, side, row)) {
                continue;
            }
            String earlierKey = ExploreLabels.comparisonKey(groupBy, row.key(), compare, days, unitBuckets);
            ExploreRowData counterpart = earlierByKey.get(earlierKey);
            matched.add(earlierKey);
            rows.add(new ExploreRowDto(
                    row.key(),
                    ExploreLabels.label(groupBy, row.key(), row.label()),
                    ExploreMeasures.value(measure, side, row),
                    comparing ? comparisonValue(measure, side, counterpart) : null,
                    ExploreMeasures.count(measure, side, row),
                    ExploreMeasures.refunded(measure, row)));
        }
        if (comparing && !groupBy.isTime()) {
            earlier.stream()
                    .filter(row -> !matched.contains(row.key()) && ExploreMeasures.hasActivity(measure, side, row))
                    .forEach(row -> rows.add(new ExploreRowDto(
                            row.key(), ExploreLabels.label(groupBy, row.key(), row.label()), BigDecimal.ZERO,
                            ExploreMeasures.value(measure, side, row), 0L, BigDecimal.ZERO)));
        }
        rows.sort(Comparator.comparing(ExploreRowDto::value, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(row -> Objects.toString(row.label(), "")));
        return rows;
    }

    private static int bucketCount(ExploreGroupBy unit, DateWindow window) {
        LocalDate first = window.start().toLocalDate();
        LocalDate last = window.end().minusDays(1).toLocalDate();
        return last.isBefore(first) ? 0 : ExploreBuckets.count(unit, first, last);
    }

    private BigDecimal comparisonValue(ExploreMeasure measure, ExploreSide side, ExploreRowData counterpart) {
        return counterpart == null ? BigDecimal.ZERO : ExploreMeasures.value(measure, side, counterpart);
    }
}
