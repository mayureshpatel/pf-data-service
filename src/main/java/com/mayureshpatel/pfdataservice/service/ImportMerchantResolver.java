package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.domain.merchant.MerchantRule;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantRuleRepository;
import com.mayureshpatel.pfdataservice.service.categorization.RuleMatcher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

@Component
@RequiredArgsConstructor
public class ImportMerchantResolver {

    private final MerchantService merchantService;
    private final MerchantRuleRepository merchantRuleRepository;
    private final RuleMatcher ruleMatcher;

    public record ImportRow(String description, BigDecimal amount) {
    }

    public List<Merchant> resolveMerchants(Long userId, List<ImportRow> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<String, Merchant> links = merchantService.findMatchingMerchants(userId, descriptionsOf(rows));
        return resolve(userId, rows, links, Function.identity());
    }

    public List<Long> resolveMerchantIds(Long userId, List<ImportRow> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<String, Long> links = merchantService.findMatchingMerchantIds(userId, descriptionsOf(rows));
        return resolve(userId, rows, links, Merchant::getId);
    }

    public void requireOwnedMerchants(Long userId, Collection<Long> merchantIds) {
        merchantService.requireOwnedMerchants(userId, merchantIds);
    }

    private <T> List<T> resolve(Long userId, List<ImportRow> rows, Map<String, T> links, Function<Merchant, T> fromRule) {
        List<MerchantRule> rules = null;
        List<T> resolved = new ArrayList<>(rows.size());
        for (ImportRow row : rows) {
            T match = links.get(row.description());
            if (match == null) {
                if (rules == null) {
                    rules = merchantRuleRepository.findByUserId(userId);
                }
                match = firstMatchingRuleMerchant(rules, row, fromRule);
            }
            resolved.add(match);
        }
        return resolved;
    }

    private <T> T firstMatchingRuleMerchant(List<MerchantRule> rules, ImportRow row, Function<Merchant, T> fromRule) {
        MerchantRule rule = firstMatchingRule(rules, row);
        return rule == null ? null : fromRule.apply(rule.getMerchant());
    }

    public MerchantRule firstMatchingRule(List<MerchantRule> rules, ImportRow row) {
        for (MerchantRule rule : rules) {
            Merchant merchant = rule.getMerchant();
            if (merchant != null && merchant.getId() != null && ruleMatcher.matches(row.description(), row.amount(), rule)) {
                return rule;
            }
        }
        return null;
    }

    private static List<String> descriptionsOf(List<ImportRow> rows) {
        return rows.stream().map(ImportRow::description).toList();
    }
}
