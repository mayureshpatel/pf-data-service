package com.mayureshpatel.pfdataservice.dto.report.explore;

import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ExploreTransactionDto(Long id, LocalDate date, String description, String merchantName, String accountName,
                                    String categoryName, BigDecimal amount, TransactionType type) {
}
