package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public final class PatternGrouping {

    public static Map<String, List<Transaction>> groupEligibleExpenses(List<Transaction> transactions, Set<String> excludedKeys) {
        Map<String, List<Transaction>> groups = new HashMap<>();

        for (Transaction t : transactions) {
            String key = DescriptionKeys.fold(nameOf(t));
            if (key.isEmpty() || excludedKeys.contains(key)) continue;

            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(t);
        }

        return groups;
    }

    public static String nameOf(Transaction t) {
        return t.getMerchant() != null ? t.getMerchant().getName() : t.getDescription();
    }

    public static String displayName(List<Transaction> group) {
        return group.stream()
                .map(t -> nameOf(t).strip())
                .collect(Collectors.groupingBy(n -> n, LinkedHashMap::new, Collectors.counting()))
                .entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse("");
    }

    public static PriceChange findPriceChange(List<Transaction> datedGroup) {
        BigDecimal latest = datedGroup.get(datedGroup.size() - 1).getAmount();
        if (latest == null) {
            return null;
        }
        int runStart = datedGroup.size() - 1;
        while (runStart > 0 && latest.compareTo(amountOrZero(datedGroup.get(runStart - 1))) == 0) {
            runStart--;
        }
        if (runStart == 0) {
            return null;
        }
        return new PriceChange(
                datedGroup.get(runStart - 1).getAmount(),
                datedGroup.get(runStart).getTransactionDate().toLocalDate());
    }

    private static BigDecimal amountOrZero(Transaction t) {
        return t.getAmount() != null ? t.getAmount() : BigDecimal.ZERO;
    }

    public record PriceChange(BigDecimal previousAmount, LocalDate changedOn) {
    }
}
