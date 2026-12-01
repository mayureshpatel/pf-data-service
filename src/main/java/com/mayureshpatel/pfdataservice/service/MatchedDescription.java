package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record MatchedDescription(String description, BigDecimal amount, int transactionCount) {

    public static List<MatchedDescription> collapse(List<Transaction> transactions) {
        Map<String, MatchedDescription> byKey = new LinkedHashMap<>();
        for (Transaction transaction : transactions) {
            byKey.merge(key(transaction.getDescription(), transaction.getAmount()),
                    new MatchedDescription(transaction.getDescription(), transaction.getAmount(), 1),
                    (existing, added) -> new MatchedDescription(existing.description(), existing.amount(),
                            existing.transactionCount() + added.transactionCount()));
        }
        return List.copyOf(byKey.values());
    }

    private static String key(String description, BigDecimal amount) {
        String amountKey = amount != null ? amount.stripTrailingZeros().toPlainString() : "";
        return amountKey + '\u0000' + description;
    }
}
