package com.mayureshpatel.pfdataservice.dto.rule;

import java.util.List;

public record RuleApplicationUndoResultDto(
        int restoredCount,
        List<Long> skippedTransactionIds,
        boolean categoryRuleDeleted,
        boolean merchantRuleDeleted
) {
}
