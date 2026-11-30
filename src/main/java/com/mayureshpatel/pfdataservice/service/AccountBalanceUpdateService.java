package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.repository.account.AccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import java.util.function.UnaryOperator;

@Service
@RequiredArgsConstructor
public class AccountBalanceUpdateService {
    private static final int MAX_BALANCE_UPDATE_ATTEMPTS = 3;

    private final AccountRepository accountRepository;

    public Account applyWithRetry(Long userId, Account account, UnaryOperator<Account> transform) {
        Account currentAccount = account;
        for (int attempt = 1; attempt <= MAX_BALANCE_UPDATE_ATTEMPTS; attempt++) {
            Account updated = transform.apply(currentAccount);
            try {
                accountRepository.updateBalance(userId, updated.getId(), updated.getCurrentBalance(), currentAccount.getVersion());
                return updated;
            } catch (OptimisticLockingFailureException e) {
                if (attempt == MAX_BALANCE_UPDATE_ATTEMPTS) {
                    throw e;
                }
                currentAccount = accountRepository.findById(currentAccount.getId())
                        .orElseThrow(() -> new ResourceNotFoundException("Account not found"));
            }
        }
        throw new IllegalStateException("unreachable");
    }
}
