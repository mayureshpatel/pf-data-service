package com.mayureshpatel.pfdataservice.service.categorization;

import com.mayureshpatel.pfdataservice.domain.category.CategoryRule;
import com.mayureshpatel.pfdataservice.domain.category.MatchType;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionUpdateRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@Slf4j
@RequiredArgsConstructor
public class RuleBasedCategorizationStrategy implements CategorizationStrategy {

    private final RuleMatcher ruleMatcher;

    @Override
    public Optional<Long> categorize(Transaction transaction, CategorizationContext context) {
        if (transaction.getDescription() == null || context.getRules() == null) {
            return Optional.empty();
        }

        for (CategoryRule rule : context.getRules()) {
            if (ruleMatcher.matches(transaction.getDescription(), transaction.getAmount(), rule)) {
                return Optional.of(rule.getCategory().getId());
            }
        }

        return Optional.empty();
    }

    @Override
    public Optional<Long> categorize(TransactionUpdateRequest transaction, CategorizationContext context) {
        if (transaction.getDescription() == null || context.getRules() == null) {
            return Optional.empty();
        }

        for (CategoryRule rule : context.getRules()) {
            if (ruleMatcher.matches(transaction.getDescription(), transaction.getAmount(), rule)) {
                return Optional.of(rule.getCategory().getId());
            }
        }

        return Optional.empty();
    }

    @Override
    public int getOrder() {
        return 100;
    }
}
