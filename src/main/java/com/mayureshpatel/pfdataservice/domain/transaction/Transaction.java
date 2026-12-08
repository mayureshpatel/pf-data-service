package com.mayureshpatel.pfdataservice.domain.transaction;

import com.mayureshpatel.pfdataservice.domain.TableAudit;
import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.domain.category.Category;
import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

@Getter
@SuperBuilder(toBuilder = true)
@ToString
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Transaction {

    @EqualsAndHashCode.Include
    private Long id;
    private Account account;
    private Category category;
    private BigDecimal amount;
    private OffsetDateTime transactionDate;
    private OffsetDateTime postDate;
    private String description;
    private Merchant merchant;
    private TransactionType type;

    private List<Tag> tags;

    @ToString.Exclude
    private TableAudit audit;

    public BigDecimal getNetChange() {
        if (amount == null) {
            return BigDecimal.ZERO;
        }

        if (type == TransactionType.ADJUSTMENT) {
            return amount;
        }

        if (type == TransactionType.INCOME || type == TransactionType.TRANSFER_IN
                || type == TransactionType.CONTRIBUTION || type == TransactionType.EMPLOYER_CONTRIBUTION
                || type == TransactionType.EARNINGS || type == TransactionType.REFUND) {
            return amount.abs();
        }

        return amount.abs().negate();
    }
}
