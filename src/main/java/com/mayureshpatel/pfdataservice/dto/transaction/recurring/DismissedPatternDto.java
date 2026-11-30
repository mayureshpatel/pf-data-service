package com.mayureshpatel.pfdataservice.dto.transaction.recurring;

import java.time.OffsetDateTime;

public record DismissedPatternDto(
        Long id,
        String patternKey,
        String name,
        OffsetDateTime dismissedAt
) {
}
