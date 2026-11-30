package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.domain.transaction.RecurringCharge;
import com.mayureshpatel.pfdataservice.domain.transaction.RecurringTransaction;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.DismissPatternRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.DismissedPatternDto;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.RecurringSuggestionDto;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.RecurringTransactionCreateRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.RecurringTransactionDto;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.RecurringTransactionUpdateRequest;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.mapper.RecurringTransactionDtoMapper;
import com.mayureshpatel.pfdataservice.repository.account.AccountRepository;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantRepository;
import com.mayureshpatel.pfdataservice.repository.recurring_history.DismissedPatternRepository;
import com.mayureshpatel.pfdataservice.repository.recurring_history.RecurringTransactionRepository;
import com.mayureshpatel.pfdataservice.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecurringTransactionService {

    private final RecurringTransactionRepository recurringRepository;
    private final AccountRepository accountRepository;
    private final UserRepository userRepository;
    private final MerchantRepository merchantRepository;
    private final RecurringSuggestionFinder suggestionFinder;
    private final DismissedPatternRepository dismissedRepository;

    public List<RecurringTransactionDto> getRecurringTransactions(Long userId) {
        LocalDate today = LocalDate.now();
        Map<Long, List<RecurringCharge>> charges = recurringRepository.findRecentChargesByRecurringId(userId);
        return recurringRepository.findAllByUserId(userId).stream()
                .map(item -> RecurringTransactionDtoMapper.toDto(
                        item, RecurringProjection.project(item, charges.getOrDefault(item.getId(), List.of()), today)))
                .sorted(Comparator.comparing(RecurringTransactionDto::projectedNextDate,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    public List<RecurringSuggestionDto> findSuggestions(Long userId) {
        return suggestionFinder.findSuggestions(userId);
    }

    @Transactional
    public int createRecurringTransaction(Long userId, RecurringTransactionCreateRequest request) {
        userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (request.accountId() != null) {
            Account account = accountRepository.findById(request.accountId())
                    .orElseThrow(() -> new ResourceNotFoundException("Account not found"));
            if (!account.getUserId().equals(userId)) {
                throw new AccessDeniedException("Access denied to account");
            }
        }

        if (request.merchantId() != null && request.merchantId() > 0) {
            merchantRepository.findByIdAndUserId(request.merchantId(), userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Merchant not found"));
        }

        return recurringRepository.insert(request, userId);
    }

    @Transactional
    public int updateRecurringTransaction(Long userId, RecurringTransactionUpdateRequest request) {
        RecurringTransaction recurring = recurringRepository.findById(request.id())
                .orElseThrow(() -> new ResourceNotFoundException("Recurring transaction not found"));

        if (!recurring.getUserId().equals(userId)) {
            throw new AccessDeniedException("Access denied");
        }

        if (request.accountId() != null) {
            Account account = accountRepository.findById(request.accountId())
                    .orElseThrow(() -> new ResourceNotFoundException("Account not found"));

            if (!account.getUserId().equals(userId)) {
                throw new AccessDeniedException("Access denied to account");
            }
        }

        if (request.merchantId() != null && request.merchantId() > 0) {
            merchantRepository.findByIdAndUserId(request.merchantId(), userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Merchant not found"));
        }

        return recurringRepository.update(request, userId);
    }

    @Transactional
    public int deleteRecurringTransaction(Long userId, Long id) {
        RecurringTransaction recurring = recurringRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Recurring transaction not found"));

        if (!recurring.getUserId().equals(userId)) {
            throw new AccessDeniedException("Access denied");
        }

        return recurringRepository.delete(id, userId);
    }

    public List<DismissedPatternDto> getDismissedPatterns(Long userId) {
        return dismissedRepository.findByUserId(userId);
    }

    @Transactional
    public Long dismissPattern(Long userId, DismissPatternRequest request) {
        return dismissedRepository.insert(userId, DescriptionKeys.fold(request.patternKey()), request.name().strip());
    }

    @Transactional
    public void restoreDismissedPattern(Long userId, Long id) {
        if (dismissedRepository.deleteByIdAndUserId(id, userId) == 0) {
            throw new ResourceNotFoundException("Dismissed pattern not found");
        }
    }
}
