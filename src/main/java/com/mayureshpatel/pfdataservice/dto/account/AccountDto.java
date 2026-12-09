package com.mayureshpatel.pfdataservice.dto.account;

import java.time.LocalDate;
import com.mayureshpatel.pfdataservice.domain.account.BalanceMode;
import com.mayureshpatel.pfdataservice.domain.bank.BankName;
import com.mayureshpatel.pfdataservice.dto.currency.CurrencyDto;
import com.mayureshpatel.pfdataservice.dto.user.UserDto;
import lombok.Builder;

import java.math.BigDecimal;

@Builder
public record AccountDto(
        Long id,
        UserDto user,
        String name,
        AccountTypeDto type,
        BigDecimal currentBalance,
        CurrencyDto currency,
        BankName bank,
        Long version,
        BalanceMode balanceMode,
        BigDecimal moneyIn,
        BigDecimal gain,
        long transactionCount,
        LocalDate openedOn
) {
}
