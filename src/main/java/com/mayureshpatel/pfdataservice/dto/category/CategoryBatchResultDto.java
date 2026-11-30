package com.mayureshpatel.pfdataservice.dto.category;

import java.util.List;

public record CategoryBatchResultDto(
        int createdCount,
        int createdParents,
        int createdSubcategories,
        List<CategoryBatchSkippedDto> skipped
) {
}
