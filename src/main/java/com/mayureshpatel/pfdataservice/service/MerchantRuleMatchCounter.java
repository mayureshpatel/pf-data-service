package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.merchant.MerchantRule;
import com.mayureshpatel.pfdataservice.dto.transaction.DescriptionAmountDto;
import com.mayureshpatel.pfdataservice.service.categorization.RuleMatcher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class MerchantRuleMatchCounter {

    private final RuleMatcher ruleMatcher;

    public record Counts(int descriptionCount, int transactionCount) {
    }

    public Map<Long, Counts> count(List<MerchantRule> rules, List<DescriptionAmountDto> rows) {
        int size = rows.size();
        String[] keys = new String[size];
        for (int i = 0; i < size; i++) {
            keys[i] = DescriptionKeys.fold(rows.get(i).description());
        }

        Map<Long, Counts> counts = new HashMap<>();
        for (MerchantRule rule : rules) {
            Set<String> descriptions = new HashSet<>();
            int transactions = 0;
            for (int i = 0; i < size; i++) {
                DescriptionAmountDto row = rows.get(i);
                if (ruleMatcher.matches(row.description(), row.amount(), rule)) {
                    transactions++;
                    descriptions.add(keys[i]);
                }
            }
            counts.put(rule.getId(), new Counts(descriptions.size(), transactions));
        }
        return counts;
    }
}
