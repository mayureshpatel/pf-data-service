package com.mayureshpatel.pfdataservice.service.transfer;

import com.mayureshpatel.pfdataservice.domain.account.AccountType;
import com.mayureshpatel.pfdataservice.domain.category.Category;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.dto.transaction.TransferSuggestionDto;
import com.mayureshpatel.pfdataservice.mapper.TransactionDtoMapper;
import org.springframework.stereotype.Component;

import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Component
public class TransferMatcher {

    private static final int MAX_DAYS_APART_FOR_TRANSFER_MATCH = 3;
    private static final int MAX_DAYS_APART_FOR_RELATED_TRANSFER_MATCH = 7;
    private static final String TRANSFERS_CATEGORY_NAME = "Transfers";
    private static final String CREDIT_CARD_ACCOUNT_TYPE_CODE = "CREDIT_CARD";

    public List<TransferSuggestionDto> findMatches(List<Transaction> transactions) {
        List<Transaction> sorted = transactions.stream()
                .sorted(Comparator.comparing(Transaction::getTransactionDate))
                .toList();

        List<TransferSuggestionDto> suggestions = new ArrayList<>();
        Set<Long> matchedIds = new HashSet<>();

        for (int i = 0; i < sorted.size(); i++) {
            Transaction t1 = sorted.get(i);
            if (matchedIds.contains(t1.getId())) continue;

            findMatchForTransaction(sorted, i, t1, matchedIds).ifPresent(suggestions::add);
        }
        return suggestions;
    }

    private Optional<TransferSuggestionDto> findMatchForTransaction(List<Transaction> sorted, int t1Index, Transaction t1, Set<Long> matchedIds) {
        Transaction best = null;
        long bestDaysDiff = Long.MAX_VALUE;

        for (int j = t1Index + 1; j < sorted.size(); j++) {
            Transaction t2 = sorted.get(j);
            if (matchedIds.contains(t2.getId())) continue;

            long daysDiff = Math.abs(ChronoUnit.DAYS.between(t1.getTransactionDate(), t2.getTransactionDate()));

            if (daysDiff > MAX_DAYS_APART_FOR_RELATED_TRANSFER_MATCH) {
                break;
            }

            if (daysDiff < bestDaysDiff && isTransferMatch(t1, t2)
                    && (daysDiff <= MAX_DAYS_APART_FOR_TRANSFER_MATCH || looksLikeSameTransfer(t1, t2))) {
                best = t2;
                bestDaysDiff = daysDiff;
            }
        }

        if (best == null) {
            return Optional.empty();
        }
        matchedIds.add(t1.getId());
        matchedIds.add(best.getId());
        return Optional.of(new TransferSuggestionDto(
                TransactionDtoMapper.toDto(t1),
                TransactionDtoMapper.toDto(best),
                0.9 - (bestDaysDiff * 0.1)
        ));
    }

    private boolean looksLikeSameTransfer(Transaction t1, Transaction t2) {
        return (inTransfersCategory(t1) && inTransfersCategory(t2))
                || isCreditCard(t1) || isCreditCard(t2);
    }

    private boolean inTransfersCategory(Transaction t) {
        Category category = t.getCategory();
        if (category == null) return false;
        return TRANSFERS_CATEGORY_NAME.equalsIgnoreCase(category.getName())
                || (category.getParent() != null && TRANSFERS_CATEGORY_NAME.equalsIgnoreCase(category.getParent().getName()));
    }

    private boolean isCreditCard(Transaction t) {
        AccountType type = t.getAccount().getType();
        return type != null && CREDIT_CARD_ACCOUNT_TYPE_CODE.equals(type.getCode());
    }

    private boolean isTransferMatch(Transaction t1, Transaction t2) {
        return t1.getAmount().compareTo(t2.getAmount()) == 0
                && t1.getType() != t2.getType()
                && !t1.getAccount().getId().equals(t2.getAccount().getId());
    }
}
