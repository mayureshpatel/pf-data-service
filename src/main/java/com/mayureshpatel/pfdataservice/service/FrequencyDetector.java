package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.transaction.Frequency;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import lombok.NoArgsConstructor;

import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public final class FrequencyDetector {

    private static final int OUTLIER_MIN_GAPS = 8;
    private static final double OUTLIER_SHARE_REQUIRED = 0.85;

    public static Frequency detect(List<Transaction> group) {
        List<Long> intervals = computeIntervals(group);
        boolean longHistory = intervals.size() >= OUTLIER_MIN_GAPS;
        double center = longHistory ? median(intervals) : intervals.stream().mapToLong(val -> val).average().orElse(0);
        Frequency frequency = classifyFrequency(center);
        if (frequency == null) {
            return null;
        }
        double tolerance = toleranceDays(frequency);
        long within = intervals.stream().filter(i -> Math.abs(i - center) < tolerance).count();
        boolean stable = longHistory
                ? within >= Math.ceil(OUTLIER_SHARE_REQUIRED * intervals.size())
                : within == intervals.size();

        return stable ? frequency : null;
    }

    private static double median(List<Long> values) {
        List<Long> sorted = values.stream().sorted().toList();
        int mid = sorted.size() / 2;
        return sorted.size() % 2 == 1 ? sorted.get(mid) : (sorted.get(mid - 1) + sorted.get(mid)) / 2.0;
    }

    private static double toleranceDays(Frequency frequency) {
        return switch (frequency) {
            case WEEKLY -> 2;
            case BI_WEEKLY, MONTHLY -> 5;
            case QUARTERLY -> 10;
            case YEARLY -> 14;
        };
    }

    private static List<Long> computeIntervals(List<Transaction> group) {
        List<Long> intervals = new ArrayList<>();
        for (int i = 1; i < group.size(); i++) {
            intervals.add(ChronoUnit.DAYS.between(
                    group.get(i - 1).getTransactionDate(),
                    group.get(i).getTransactionDate()));
        }
        return intervals;
    }

    private static Frequency classifyFrequency(double avgInterval) {
        Frequency shortTerm = classifyShortTermFrequency(avgInterval);
        return shortTerm != null ? shortTerm : classifyLongTermFrequency(avgInterval);
    }

    private static Frequency classifyShortTermFrequency(double avgInterval) {
        if (avgInterval >= 25 && avgInterval <= 35) return Frequency.MONTHLY;
        if (avgInterval >= 6 && avgInterval <= 8) return Frequency.WEEKLY;
        if (avgInterval >= 13 && avgInterval <= 16) return Frequency.BI_WEEKLY;
        return null;
    }

    private static Frequency classifyLongTermFrequency(double avgInterval) {
        if (avgInterval >= 85 && avgInterval <= 95) return Frequency.QUARTERLY;
        if (avgInterval >= 360 && avgInterval <= 370) return Frequency.YEARLY;
        return null;
    }
}
