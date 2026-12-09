package com.mayureshpatel.pfdataservice.mapper;

import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.domain.bank.BankName;
import com.mayureshpatel.pfdataservice.dto.account.AccountDto;
import com.mayureshpatel.pfdataservice.dto.account.AccountTypeDto;
import com.mayureshpatel.pfdataservice.dto.currency.CurrencyDto;
import com.mayureshpatel.pfdataservice.dto.user.UserDto;

import java.math.BigDecimal;

public final class AccountDtoMapper {

    private AccountDtoMapper() {
    }

    public static AccountDto toDto(Account account) {
        if (account == null) {
            return null;
        }

        UserDto user = null;
        BankName bankName = null;
        if (account.getUserId() != null) {
            user = new UserDto(account.getUserId(), null, null);
        }

        if (account.getBankCode() != null && !account.getBankCode().isBlank()) {
            bankName = BankName.fromString(account.getBankCode());
        }

        BigDecimal moneyIn = account.isManualBalance() ? account.getMoneyIn() : null;
        BigDecimal gain = account.isManualBalance() ? gainOver(moneyIn, account.getLatestRecordedBalance()) : null;

        return new AccountDto(
                account.getId(),
                user,
                account.getName(),
                toTypeDto(account),
                displayBalance(account),
                toCurrencyDto(account),
                bankName,
                account.getVersion(),
                account.getBalanceMode(),
                moneyIn,
                gain,
                account.getTransactionCount(),
                account.getOpenedOn()
        );
    }

    private static BigDecimal displayBalance(Account account) {
        BigDecimal balance = account.getCurrentBalance();
        if (balance == null || account.getType() == null || account.getType().isAsset()) {
            return balance;
        }
        return balance.abs().negate();
    }

    private static AccountTypeDto toTypeDto(Account account) {
        if (account.getType() == null) {
            return null;
        }
        return new AccountTypeDto(
                account.getType().getCode(),
                account.getType().getLabel(),
                account.getType().isAsset(),
                account.getType().getSortOrder(),
                account.getType().isActive(),
                account.getType().getIcon(),
                account.getType().getColor()
        );
    }

    private static CurrencyDto toCurrencyDto(Account account) {
        if (account.getCurrency() == null) {
            return null;
        }
        return new CurrencyDto(
                account.getCurrency().getCode(),
                account.getCurrency().getName(),
                account.getCurrency().getSymbol(),
                account.getCurrency().isActive());
    }

    private static BigDecimal gainOver(BigDecimal moneyIn, BigDecimal latestRecordedBalance) {
        if (moneyIn == null || latestRecordedBalance == null) {
            return null;
        }
        return latestRecordedBalance.subtract(moneyIn);
    }
}
