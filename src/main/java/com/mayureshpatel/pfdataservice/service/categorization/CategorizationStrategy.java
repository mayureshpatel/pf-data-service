package com.mayureshpatel.pfdataservice.service.categorization;

import com.mayureshpatel.pfdataservice.domain.category.Category;
import com.mayureshpatel.pfdataservice.domain.category.CategoryRule;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionUpdateRequest;
import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.util.Optional;

public interface CategorizationStrategy {

    @Getter
    @Builder
    class CategorizationContext {
        private final Long userId;
        private final List<CategoryRule> rules;
        private final List<Category> categories;
    }

    Optional<Long> categorize(Transaction transaction, CategorizationContext context);

    Optional<Long> categorize(TransactionUpdateRequest transaction, CategorizationContext context);

    int getOrder();
}
