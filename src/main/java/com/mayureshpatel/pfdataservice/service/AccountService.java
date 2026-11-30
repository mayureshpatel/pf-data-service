package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.domain.account.BalanceMode;
import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;
import com.mayureshpatel.pfdataservice.dto.account.AccountCreateRequest;
import com.mayureshpatel.pfdataservice.dto.account.AccountDto;
import com.mayureshpatel.pfdataservice.dto.account.AccountReconcileRequest;
import com.mayureshpatel.pfdataservice.dto.account.AccountSnapshotDto;
import com.mayureshpatel.pfdataservice.dto.account.AccountUpdateRequest;
import com.mayureshpatel.pfdataservice.dto.account.BalanceEntryRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionCreateRequest;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.mapper.AccountDtoMapper;
import com.mayureshpatel.pfdataservice.repository.account.AccountRepository;
import com.mayureshpatel.pfdataservice.repository.account.AccountSnapshotRepository;
import com.mayureshpatel.pfdataservice.repository.recurring_history.RecurringTransactionRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionRepository;
import com.mayureshpatel.pfdataservice.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AccountService {

    private static final String ACCOUNT_NOT_FOUND = "Account not found";

    private final AccountRepository accountRepository;
    private final UserRepository userRepository;
    private final TransactionRepository transactionRepository;
    private final RecurringTransactionRepository recurringTransactionRepository;
    private final AccountSnapshotRepository snapshotRepository;

    @Transactional(readOnly = true)
    public List<AccountDto> getAllAccountsByUserId(Long userId) {
        return accountRepository.findAllByUserId(userId).stream()
                .map(AccountDtoMapper::toDto)
                .toList();
    }

    @Transactional
    public int createAccount(Long userId, AccountCreateRequest request) {
        this.userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        int accountId = accountRepository.insert(userId, request);

        BigDecimal startingBalance = request.getStartingBalance();
        if (BalanceMode.MANUAL.name().equals(request.getBalanceMode())
                && startingBalance != null && startingBalance.signum() != 0) {
            snapshotRepository.upsert((long) accountId, LocalDate.now(), startingBalance);
        }
        return accountId;
    }

    @Transactional
    public int updateAccount(Long userId, AccountUpdateRequest request) {
        this.userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        accountRepository.findByIdAndUserId(request.getId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found."));

        return accountRepository.update(userId, request);
    }

    @Transactional
    public int reconcileAccount(Long userId, AccountReconcileRequest request) {
        Account account = accountRepository.findByIdAndUserId(request.getAccountId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException(ACCOUNT_NOT_FOUND));

        if (account.isManualBalance()) {
            return recordBalance(userId, new BalanceEntryRequest(
                    request.getAccountId(), request.getNewBalance(), LocalDate.now(), request.getVersion()));
        }

        BigDecimal currentBalance = account.getCurrentBalance();
        BigDecimal diff = request.getNewBalance().subtract(currentBalance);

        if (diff.compareTo(BigDecimal.ZERO) == 0) {
            return 0;
        }

        accountRepository.reconcile(userId, request.getAccountId(), request.getNewBalance(), request.getVersion());

        TransactionCreateRequest adjustmentTransaction = createAdjustmentTransaction(account, diff);
        return this.transactionRepository.insert(adjustmentTransaction);
    }

    @Transactional
    public int recordBalance(Long userId, BalanceEntryRequest request) {
        Account account = accountRepository.findByIdAndUserId(request.accountId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException(ACCOUNT_NOT_FOUND));

        if (!account.isManualBalance()) {
            throw new IllegalArgumentException("Balance can only be entered on a manual-balance account.");
        }

        if (account.getVersion() != null && !account.getVersion().equals(request.version())) {
            throw new OptimisticLockingFailureException("Account balance entry failed due to concurrent modification");
        }

        int snapshotId = snapshotRepository.upsert(request.accountId(), request.asOfDate(), request.balance());

        boolean isLatest = snapshotRepository.findLatestSnapshotDate(request.accountId())
                .map(latest -> !latest.isAfter(request.asOfDate()))
                .orElse(true);
        if (isLatest) {
            accountRepository.reconcile(userId, request.accountId(), request.balance(), request.version());
        }
        return snapshotId;
    }

    @Transactional(readOnly = true)
    public List<AccountSnapshotDto> getBalanceHistory(Long userId, Long accountId) {
        Account account = accountRepository.findByIdAndUserId(accountId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(ACCOUNT_NOT_FOUND));
        AccountDto accountDto = AccountDtoMapper.toDto(account);

        return snapshotRepository.findAllByAccountIdNewestFirst(accountId).stream()
                .map(snapshot -> new AccountSnapshotDto(
                        snapshot.getId(), accountDto, snapshot.getSnapshotDate(), snapshot.getBalance()))
                .toList();
    }

    private TransactionCreateRequest createAdjustmentTransaction(Account account, BigDecimal diff) {
        return TransactionCreateRequest.builder()
                .accountId(account.getId())
                .amount(diff)
                .transactionDate(OffsetDateTime.now())
                .description("Balance Reconciliation")
                .type(TransactionType.ADJUSTMENT.name())
                .build();
    }

    @Transactional
    public int deleteAccount(Long userId, Long accountId) throws AccessDeniedException, IllegalStateException {
        userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new ResourceNotFoundException(ACCOUNT_NOT_FOUND));

        if (!account.getUserId().equals(userId)) {
            throw new AccessDeniedException("Access denied");
        }

        long transactionCount = transactionRepository.countByAccountId(accountId);
        if (transactionCount > 0) {
            throw new IllegalStateException(
                    "Cannot delete account with existing transactions. " +
                            "Please delete or move the " + transactionCount + " transaction(s) first."
            );
        }

        long recurringCount = recurringTransactionRepository.countByAccountId(accountId);
        if (recurringCount > 0) {
            throw new IllegalStateException(
                    "Cannot delete account with existing recurring transactions. " +
                            "Please delete or reassign the " + recurringCount + " recurring transaction(s) first."
            );
        }

        return accountRepository.deleteById(accountId, userId);
    }
}
