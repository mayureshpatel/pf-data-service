package com.mayureshpatel.pfdataservice.dto.merchant;

import java.util.List;

public record DescriptionLinkUndoResultDto(
        int linksRestored,
        int linksSkipped,
        int transactionsRestored,
        List<Long> skippedTransactionIds
) {
}
