package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.domain.category.Category;
import com.mayureshpatel.pfdataservice.domain.category.CategoryRule;
import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;
import com.mayureshpatel.pfdataservice.dto.category.CategoryDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantDto;
import com.mayureshpatel.pfdataservice.dto.transaction.*;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.mapper.CategoryDtoMapper;
import com.mayureshpatel.pfdataservice.mapper.MerchantDtoMapper;
import com.mayureshpatel.pfdataservice.mapper.TransactionDtoMapper;
import com.mayureshpatel.pfdataservice.repository.account.AccountRepository;
import com.mayureshpatel.pfdataservice.repository.category.CategoryRepository;
import com.mayureshpatel.pfdataservice.repository.category.CategoryRuleRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.specification.TransactionSpecification;
import com.mayureshpatel.pfdataservice.repository.transaction.specification.TransactionSpecification.TransactionFilter;
import com.mayureshpatel.pfdataservice.service.categorization.TransactionCategorizer;
import com.mayureshpatel.pfdataservice.service.transfer.TransferMatcher;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TransactionService {
    private static final String ACCOUNT_NOT_FOUND = "Account not found";

    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final CategoryRepository categoryRepository;
    private final TransactionCategorizer categorizer;
    private final CategoryRuleRepository categoryRuleRepository;
    private final TransferMatcher transferMatcher;
    private final MerchantService merchantService;
    private final AccountBalanceUpdateService accountBalanceUpdateService;

    public List<TransferSuggestionDto> findPotentialTransfers(Long userId) {
        LocalDate startDate = LocalDate.now().minusYears(5);
        List<Transaction> transactions = transactionRepository.findRecentNonTransferTransactions(userId, startDate);

        return transferMatcher.findMatches(transactions);
    }

    @Transactional
    public void markAsTransfer(Long userId, List<Long> transactionIds) {
        List<Transaction> transactions = transactionRepository.findAllById(userId, transactionIds);
        validateMarkable(userId, transactionIds, transactions);

        List<Transaction> updatedTransactions = new ArrayList<>();
        for (Transaction t : transactions) {
            Account account = accountRepository.findById(t.getAccount().getId())
                    .orElseThrow(() -> new ResourceNotFoundException(ACCOUNT_NOT_FOUND));

            TransactionType newType;
            if (t.getType().marksAsTransferIn()) {
                newType = TransactionType.TRANSFER_IN;
            } else {
                newType = TransactionType.TRANSFER_OUT;
            }

            Transaction updatedT = t.toBuilder().type(newType).build();
            updatedTransactions.add(updatedT);

            accountBalanceUpdateService.applyWithRetry(userId, account, acc -> acc.undoTransaction(t).applyTransaction(updatedT));
        }

        transactionRepository.updateAll(userId, updatedTransactions);
    }

    @Transactional
    public void unmarkAsTransfer(Long userId, List<Long> transactionIds) {
        List<Transaction> transactions = transactionRepository.findAllById(userId, transactionIds);
        for (Transaction t : transactions) {
            if (!t.getAccount().getUserId().equals(userId)) {
                throw new AccessDeniedException("Access denied for transaction " + t.getId());
            }
        }

        if (transactions.size() != transactionIds.size()) {
            throw new ResourceNotFoundException("One or more transactions not found");
        }

        List<Transaction> updatedTransactions = new ArrayList<>();
        for (Transaction t : transactions) {
            Account account = accountRepository.findById(t.getAccount().getId())
                    .orElseThrow(() -> new ResourceNotFoundException(ACCOUNT_NOT_FOUND));

            TransactionType newType;
            if (t.getType() == TransactionType.TRANSFER_IN) {
                newType = TransactionType.INCOME;
            } else {
                newType = TransactionType.EXPENSE;
            }

            Transaction updatedT = t.toBuilder().type(newType).build();
            updatedTransactions.add(updatedT);

            accountBalanceUpdateService.applyWithRetry(userId, account, acc -> acc.undoTransaction(t).applyTransaction(updatedT));
        }

        transactionRepository.updateAll(userId, updatedTransactions);
    }

    @Transactional
    public int backfillTransferTypes(Long userId) {
        List<Transaction> misTyped = transactionRepository.findTransferInOnCreditCardAccounts(userId);

        List<Transaction> corrected = new ArrayList<>();
        for (Transaction t : misTyped) {
            Account account = accountRepository.findById(t.getAccount().getId())
                    .orElseThrow(() -> new ResourceNotFoundException(ACCOUNT_NOT_FOUND));

            Transaction correctedT = t.toBuilder().type(TransactionType.INCOME).build();
            corrected.add(correctedT);

            accountBalanceUpdateService.applyWithRetry(userId, account, acc -> acc.undoTransaction(t).applyTransaction(correctedT));
        }

        if (!corrected.isEmpty()) {
            transactionRepository.updateAll(userId, corrected);
        }
        return corrected.size();
    }

    public Page<TransactionDto> getTransactions(Long userId, TransactionType type, Pageable pageable) {
        TransactionFilter filter = new TransactionFilter(null, type, null, null, null, null, null, null, null, null);
        return getTransactions(userId, filter, pageable);
    }

    public Page<TransactionDto> getTransactions(Long userId, TransactionFilter filter, Pageable pageable) {
        return transactionRepository.findAll(TransactionSpecification.withFilter(userId, filter), pageable)
                .map(TransactionDtoMapper::toDto);
    }

    @Transactional
    public void deleteTransactions(Long userId, List<Long> transactionIds) {
        if (transactionIds == null || transactionIds.isEmpty()) return;

        List<Transaction> transactions = transactionRepository.findAllById(userId, transactionIds);

        if (transactions.size() != transactionIds.size()) {
            throw new ResourceNotFoundException("One or more transactions not found");
        }

        verifyOwnership(userId, transactions);
        undoBalanceEffects(userId, transactions);

        transactionRepository.deleteAll(userId, transactions);
    }

    private void verifyOwnership(Long userId, List<Transaction> transactions) {
        for (Transaction t : transactions) {
            if (t.getAccount() == null || !userId.equals(t.getAccount().getUserId())) {
                throw new AccessDeniedException("You do not own transaction " + t.getId());
            }
        }
    }

    private void undoBalanceEffects(Long userId, List<Transaction> transactions) {
        Map<Long, List<Transaction>> byAccount = transactions.stream()
                .collect(Collectors.groupingBy(t -> t.getAccount().getId(), LinkedHashMap::new, Collectors.toList()));
        byAccount.forEach((accountId, rows) -> {
            Account account = accountRepository.findById(accountId)
                    .orElseThrow(() -> new ResourceNotFoundException(ACCOUNT_NOT_FOUND));
            accountBalanceUpdateService.applyWithRetry(userId, account, acc -> undoAll(acc, rows));
        });
    }

    private static Account undoAll(Account account, List<Transaction> rows) {
        Account result = account;
        for (Transaction t : rows) {
            result = result.undoTransaction(t);
        }
        return result;
    }

    @Transactional
    public int createTransaction(Long userId, TransactionCreateRequest request) {
        Account account = accountRepository.findById(request.getAccountId())
                .orElseThrow(() -> new ResourceNotFoundException(ACCOUNT_NOT_FOUND));

        if (!account.getUserId().equals(userId)) {
            throw new AccessDeniedException("You do not own this account");
        }

        Long merchantId = request.getMerchantId();
        TransactionType type = parseStoredType(request.getType());
        RefundRules.requireDerivedAccount(account, type);

        Transaction transaction = Transaction.builder()
                .account(account)
                .transactionDate(request.getTransactionDate())
                .postDate(request.getPostDate())
                .amount(RefundRules.storedAmount(type, request.getAmount()))
                .description(request.getDescription())
                .type(type)
                .merchant(merchantId != null ? Merchant.builder().id(merchantId).build() : null)
                .build();

        transaction = resolveCategory(userId, transaction, request.getCategoryId());

        Transaction transactionToInsert = transaction;
        accountBalanceUpdateService.applyWithRetry(userId, account, acc -> acc.applyTransaction(transactionToInsert));

        int newTransactionId = transactionRepository.insert(transaction);

        if (merchantId != null && request.getDescription() != null && !request.getDescription().isBlank()) {
            merchantService.recordDescriptionLink(userId, merchantId, request.getDescription());
        }

        return newTransactionId;
    }

    @Transactional
    public Integer updateTransactionsBulk(Long userId, List<TransactionUpdateRequest> requests) {
        if (requests == null || requests.isEmpty()) return 0;

        return requests.stream()
                .map(request -> updateTransaction(userId, request))
                .toList().stream().mapToInt(Integer::intValue).sum();
    }

    @Transactional
    public int updateTransaction(Long userId, TransactionUpdateRequest request) {
        Transaction transaction = transactionRepository.findById(request.getId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction not found"));

        if (!transaction.getAccount().getUserId().equals(userId)) {
            throw new AccessDeniedException("You do not own this transaction");
        }

        Account currentAccount = transaction.getAccount();
        Account targetAccount = resolveTargetAccount(userId, currentAccount, request.getAccountId());

        Long merchantId = request.getMerchantId();
        TransactionType type = parseStoredType(request.getType());
        RefundRules.requireDerivedAccount(targetAccount, type);

        Transaction updatedT = transaction.toBuilder()
                .account(targetAccount)
                .amount(RefundRules.storedAmount(type, request.getAmount()))
                .transactionDate(request.getTransactionDate())
                .postDate(request.getPostDate())
                .description(request.getDescription())
                .type(type)
                .merchant(merchantId != null ? Merchant.builder().id(merchantId).build() : null)
                .build();

        updatedT = resolveCategory(userId, updatedT, request.getCategoryId());

        applyBalanceChanges(userId, currentAccount, targetAccount, transaction, updatedT);

        int updatedRowCount = transactionRepository.update(userId, updatedT);

        if (merchantId != null && request.getDescription() != null && !request.getDescription().isBlank()) {
            merchantService.recordDescriptionLink(userId, merchantId, request.getDescription());
        }

        return updatedRowCount;
    }

    private Account resolveTargetAccount(Long userId, Account currentAccount, Long requestedAccountId) {
        if (currentAccount.getId().equals(requestedAccountId)) {
            return currentAccount;
        }

        Account targetAccount = accountRepository.findById(requestedAccountId)
                .orElseThrow(() -> new ResourceNotFoundException(ACCOUNT_NOT_FOUND));

        if (!targetAccount.getUserId().equals(userId)) {
            throw new AccessDeniedException("You do not own this account");
        }
        return targetAccount;
    }

    private void applyBalanceChanges(Long userId, Account currentAccount, Account targetAccount, Transaction original, Transaction updated) {
        if (currentAccount.getId().equals(targetAccount.getId())) {
            accountBalanceUpdateService.applyWithRetry(userId, currentAccount, acc -> acc.undoTransaction(original).applyTransaction(updated));
        } else {
            accountBalanceUpdateService.applyWithRetry(userId, currentAccount, acc -> acc.undoTransaction(original));
            accountBalanceUpdateService.applyWithRetry(userId, targetAccount, acc -> acc.applyTransaction(updated));
        }
    }

    private Transaction resolveCategory(Long userId, Transaction transaction, Long requestedCategoryId) {
        if (requestedCategoryId != null) {
            Category category = categoryRepository.findById(requestedCategoryId)
                    .orElseThrow(() -> new ResourceNotFoundException("Category not found"));

            if (!category.getUserId().equals(userId)) {
                throw new AccessDeniedException("You do not have access to this category");
            }

            if (!category.isSubCategory()) {
                throw new IllegalArgumentException(
                        "Only subcategories can be assigned to transactions. " +
                                "Please select a specific subcategory under '" + category.getName() + "'.");
            }
            return transaction.toBuilder().category(category).build();
        } else {
            List<CategoryRule> rules = categoryRuleRepository.findByUserId(userId);
            List<Category> userCategories = categoryRepository.findByUserId(userId);
            Long categoryId = categorizer.guessCategory(transaction, rules, userCategories);

            if (categoryId != null && categoryId > 0) {
                Category guessed = userCategories.stream()
                        .filter(c -> c.getId().equals(categoryId))
                        .findFirst()
                        .orElse(null);
                return transaction.toBuilder().category(guessed).build();
            }
        }
        return transaction.toBuilder().category(null).build();
    }

    @Transactional
    public void deleteTransaction(Long userId, Long transactionId) {
        Transaction transaction = transactionRepository.findById(transactionId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction not found"));

        if (!transaction.getAccount().getUserId().equals(userId)) {
            throw new AccessDeniedException("You do not own this transaction");
        }

        accountBalanceUpdateService.applyWithRetry(userId, transaction.getAccount(), acc -> acc.undoTransaction(transaction));

        transactionRepository.deleteById(transactionId, userId);
    }

    public List<CategoryTransactionsDto> getCountByCategory(Long userId) {
        return transactionRepository.getCountByCategory(userId);
    }

    public List<CategoryDto> getCategoriesWithTransactions(Long userId) {
        List<Category> categories = transactionRepository.getCategoriesWithTransactions(userId);
        return categories.stream().map(CategoryDtoMapper::toDto).toList();
    }

    public List<MerchantDto> getMerchantsWithTransactions(Long userId) {
        return transactionRepository.getMerchantsWithTransactions(userId)
                .stream()
                .map(MerchantDtoMapper::toDto)
                .toList();
    }

    private static void validateMarkable(Long userId, List<Long> transactionIds, List<Transaction> transactions) {
        for (Transaction t : transactions) {
            if (!t.getAccount().getUserId().equals(userId)) {
                throw new AccessDeniedException("Access denied for transaction " + t.getId());
            }
        }

        if (transactions.size() != transactionIds.size()) {
            throw new ResourceNotFoundException("One or more transactions not found");
        }

        for (Transaction t : transactions) {
            if (TransactionType.isContributionOrEarnings(t.getType())) {
                throw new IllegalArgumentException(
                        "Transaction " + t.getId() + " is a " + t.getType() + " and cannot be marked as a transfer.");
            }
        }
    }

    private static TransactionType parseStoredType(String type) {
        TransactionType parsed = TransactionType.valueOf(type);
        if (parsed == TransactionType.TRANSFER) {
            throw new IllegalArgumentException(
                    "TRANSFER cannot be stored on a transaction; use TRANSFER_IN or TRANSFER_OUT.");
        }
        return parsed;
    }
}
