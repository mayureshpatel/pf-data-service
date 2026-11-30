package com.mayureshpatel.pfdataservice.dto.category;

import java.util.List;

public record RuleMatchPreviewDto(
        int totalMatches,
        int willCategorizeCount,
        int losesToOtherRuleCount,
        int alreadyCategorizedCount,
        boolean truncated,
        List<RuleMatchRowDto> rows,
        List<Long> willCategorizeIds
) {

    public static final int MAX_WILL_CATEGORIZE_IDS = 2000;

    public static RuleMatchPreviewDto empty() {
        return new RuleMatchPreviewDto(0, 0, 0, 0, false, List.of(), List.of());
    }
}
