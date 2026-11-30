package com.mayureshpatel.pfdataservice.dto.category;

import java.util.List;

public record RuleRefDto(
        Long id,
        List<String> keywords,
        String categoryName,
        Integer priority
) {
}
