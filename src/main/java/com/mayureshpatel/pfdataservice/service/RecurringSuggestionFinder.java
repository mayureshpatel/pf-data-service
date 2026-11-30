package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.domain.transaction.Frequency;
import com.mayureshpatel.pfdataservice.domain.transaction.RecurringTransaction;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantDto;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.RecurringSuggestionDto;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantDescriptionLinkRepository;
import com.mayureshpatel.pfdataservice.repository.recurring_history.DismissedPatternRepository;
import com.mayureshpatel.pfdataservice.repository.recurring_history.RecurringTransactionRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecurringSuggestionFinder {

    private static final int MIN_OCCURRENCES_FOR_RECURRING_PATTERN = 3;
    private static final int MIN_OCCURRENCES_FOR_YEARLY_PATTERN = 2;
    private static final int LOOKBACK_YEARS = 3;

    private final RecurringTransactionRepository recurringRepository;
    private final TransactionRepository transactionRepository;
    private final DismissedPatternRepository dismissedRepository;
    private final MerchantDescriptionLinkRepository linkRepository;

    public List<RecurringSuggestionDto> findSuggestions(Long userId) {
        Set<String> excludedKeys = findExcludedKeys(userId);

        LocalDate lookbackStart = LocalDate.now().minusYears(LOOKBACK_YEARS);
        List<Transaction> transactions = transactionRepository.findExpensesSince(userId, lookbackStart);

        Map<String, List<Transaction>> groups = PatternGrouping.groupEligibleExpenses(transactions, excludedKeys);

        List<RecurringSuggestionDto> suggestions = new ArrayList<>();
        for (Map.Entry<String, List<Transaction>> entry : groups.entrySet()) {
            RecurringSuggestionDto suggestion = analyzeGroup(entry.getKey(), entry.getValue());
            if (suggestion != null) {
                suggestions.add(suggestion);
            }
        }

        Map<String, Merchant> linked = suggestions.isEmpty()
                ? Map.of()
                : linkRepository.findMerchantsByNormalizedDescriptions(
                        userId, suggestions.stream().map(RecurringSuggestionDto::patternKey).toList());

        return suggestions.stream()
                .map(suggestion -> withLinkedMerchant(suggestion, linked.get(suggestion.patternKey())))
                .sorted(Comparator.comparingDouble(RecurringSuggestionDto::confidenceScore).reversed())
                .toList();
    }

    private static RecurringSuggestionDto withLinkedMerchant(RecurringSuggestionDto suggestion, Merchant linked) {
        return linked == null
                ? suggestion
                : suggestion.toBuilder().linkedMerchantId(linked.getId()).linkedMerchantName(linked.getName()).build();
    }

    private Set<String> findExcludedKeys(Long userId) {
        Set<String> excluded = new HashSet<>(dismissedRepository.findKeysByUserId(userId));
        Set<Long> trackedMerchantIds = new HashSet<>();
        for (RecurringTransaction tracked : recurringRepository.findAllByUserId(userId)) {
            if (tracked.getMerchant() == null) continue;
            excluded.add(DescriptionKeys.fold(tracked.getMerchant().getName()));
            if (tracked.getMerchant().getId() != null) {
                trackedMerchantIds.add(tracked.getMerchant().getId());
            }
        }
        excluded.addAll(linkRepository.findNormalizedDescriptionsByMerchantIds(userId, trackedMerchantIds));
        return excluded;
    }

    private static RecurringSuggestionDto analyzeGroup(String patternKey, List<Transaction> group) {
        List<Transaction> datedGroup = group.stream()
                .filter(t -> t.getTransactionDate() != null)
                .collect(Collectors.toList());

        if (datedGroup.size() < MIN_OCCURRENCES_FOR_YEARLY_PATTERN) {
            return null;
        }

        datedGroup.sort(Comparator.comparing(Transaction::getTransactionDate));

        Frequency frequency = FrequencyDetector.detect(datedGroup);
        if (frequency == null || !hasEnoughSightings(datedGroup.size(), frequency)) {
            return null;
        }

        Transaction lastTxn = datedGroup.get(datedGroup.size() - 1);
        LocalDate lastDate = lastTxn.getTransactionDate().toLocalDate();
        if (frequency.advance(frequency.advance(lastDate)).isBefore(LocalDate.now())) {
            return null;
        }
        PatternGrouping.PriceChange change = PatternGrouping.findPriceChange(datedGroup);
        return RecurringSuggestionDto.builder()
                .merchant(MerchantDto.builder().name(PatternGrouping.displayName(datedGroup)).build())
                .amount(lastTxn.getAmount())
                .frequency(frequency)
                .lastDate(lastDate)
                .nextDate(calculateNextDate(lastDate, frequency))
                .occurrenceCount(datedGroup.size())
                .confidenceScore(calculateConfidenceScore(datedGroup.size()))
                .accountId(lastTxn.getAccount() != null ? lastTxn.getAccount().getId() : null)
                .accountName(lastTxn.getAccount() != null ? lastTxn.getAccount().getName() : null)
                .previousAmount(change != null ? change.previousAmount() : null)
                .priceChangedOn(change != null ? change.changedOn() : null)
                .patternKey(patternKey)
                .build();
    }

    private static boolean hasEnoughSightings(int sightings, Frequency frequency) {
        int required = frequency == Frequency.YEARLY
                ? MIN_OCCURRENCES_FOR_YEARLY_PATTERN
                : MIN_OCCURRENCES_FOR_RECURRING_PATTERN;
        return sightings >= required;
    }

    private static double calculateConfidenceScore(int occurrenceCount) {
        double score = 50.0 + (occurrenceCount - MIN_OCCURRENCES_FOR_RECURRING_PATTERN) * 4.0;
        return Math.min(100.0, score);
    }

    private static LocalDate calculateNextDate(LocalDate lastDate, Frequency frequency) {
        return frequency.advance(lastDate);
    }
}
