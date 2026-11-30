package com.mayureshpatel.pfdataservice.dto.merchant;

import java.util.List;

public record MerchantRuleMatchPreviewDto(
        String targetMerchantName,
        int totalMatches,
        int willAssignCount,
        int losesToOtherRuleCount,
        int alreadyHasMerchantCount,
        int linkedCount,
        boolean truncated,
        List<MerchantRuleMatchRowDto> rows,
        List<Long> willAssignIds,
        List<MerchantRuleOverlapDto> overlaps
) {

    public static final int MAX_WILL_ASSIGN_IDS = 2000;

    public static MerchantRuleMatchPreviewDto empty(String targetMerchantName) {
        return new MerchantRuleMatchPreviewDto(targetMerchantName, 0, 0, 0, 0, 0, false, List.of(), List.of(), List.of());
    }
}
