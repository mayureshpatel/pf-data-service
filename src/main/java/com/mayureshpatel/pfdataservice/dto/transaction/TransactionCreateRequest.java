package com.mayureshpatel.pfdataservice.dto.transaction;

import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;
import jakarta.validation.constraints.*;
import lombok.Builder;
import lombok.Getter;
import lombok.ToString;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Getter
@Builder(toBuilder = true)
@ToString
public class TransactionCreateRequest {

    @NotNull(message = "Account ID cannot be null.")
    @Positive(message = "Account ID must be a positive number.")
    private final Long accountId;

    @Positive(message = "Category ID must be a positive number.")
    private final Long categoryId;

    @NotNull(message = "Starting balance cannot be null.")
    @DecimalMin(value = "-9999999999.99", message = "transaction amount must be greater than or equal to -9999999999.99")
    @DecimalMax(value = "9999999999.99", message = "transaction amount must be less than or equal to 9999999999.99")
    private final BigDecimal amount;

    @NotNull(message = "Transaction date cannot be null.")
    private final OffsetDateTime transactionDate;

    @NotBlank(message = "Description cannot be blank.")
    @Size(max = 255, message = "Description must be less than 255 characters.")
    private final String description;

    @NotBlank(message = "Type cannot be blank.")
    @Size(max = 30, message = "Type must be less than 30 characters.")
    private final String type;

    private final OffsetDateTime postDate;

    @Positive(message = "Merchant ID must be a positive number.")
    private final Long merchantId;

    public BigDecimal getNetChange() {
        if (amount == null) {
            return BigDecimal.ZERO;
        }

        if (TransactionType.ADJUSTMENT.name().equals(type)) {
            return amount;
        }

        if (TransactionType.INCOME.name().equals(type) || TransactionType.TRANSFER_IN.name().equals(type)
                || TransactionType.CONTRIBUTION.name().equals(type)
                || TransactionType.EMPLOYER_CONTRIBUTION.name().equals(type)
                || TransactionType.EARNINGS.name().equals(type)
                || TransactionType.REFUND.name().equals(type)) {
            return amount.abs();
        }

        return amount.abs().negate();
    }
}
