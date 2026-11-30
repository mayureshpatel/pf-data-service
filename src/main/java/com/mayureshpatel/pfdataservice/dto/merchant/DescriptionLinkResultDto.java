package com.mayureshpatel.pfdataservice.dto.merchant;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record DescriptionLinkResultDto(
        @NotNull(message = "A merchant id is required.")
        Long merchantId,
        int linkedCount,
        int movedCount,
        int transactionsFilled,
        @NotNull(message = "Link changes are required.")
        @Size(max = 500, message = "No more than 500 link changes can be undone at once.")
        List<@Valid @NotNull DescriptionLinkChangeDto> linkChanges,
        @NotNull(message = "Filled transaction ids are required.")
        @Size(max = MAX_FILLED, message = "No more than 50000 transactions can be undone at once.")
        List<@NotNull Long> filledTransactionIds
) {

    public static final int MAX_FILLED = 50_000;
}
