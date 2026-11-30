package com.mayureshpatel.pfdataservice.mapper;

import com.mayureshpatel.pfdataservice.domain.transaction.Frequency;
import com.mayureshpatel.pfdataservice.domain.transaction.RecurringTransaction;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.RecurringTransactionDto;
import com.mayureshpatel.pfdataservice.service.RecurringProjection;

public final class RecurringTransactionDtoMapper {

    private RecurringTransactionDtoMapper() {
    }

    public static RecurringTransactionDto toDto(RecurringTransaction recurring, RecurringProjection.Projection projection) {
        if (recurring == null) return null;
        return new RecurringTransactionDto(
                recurring.getId(),
                recurring.getUserId() != null ? recurring.getUserId() : null,
                AccountDtoMapper.toDto(recurring.getAccount()),
                MerchantDtoMapper.toDto(recurring.getMerchant()),
                recurring.getAmount(),
                Frequency.fromCode(recurring.getFrequency()),
                recurring.getLastDate(),
                recurring.getNextDate(),
                recurring.isActive(),
                projection.lastChargeDate(),
                projection.lastChargeAmount(),
                projection.projectedNextDate(),
                projection.overdue(),
                projection.priceChange()
        );
    }
}
