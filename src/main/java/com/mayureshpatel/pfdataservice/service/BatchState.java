package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.category.Category;
import com.mayureshpatel.pfdataservice.dto.category.CategoryBatchSkippedDto;
import com.mayureshpatel.pfdataservice.dto.category.CategoryCreateRequest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class BatchState {
    final Map<String, BatchParentPlan> parentsByName = new HashMap<>();
    final Map<Long, BatchParentPlan> parentsById = new HashMap<>();
    final Set<Long> subcategoryIds = new HashSet<>();
    final List<BatchParentPlan> newParents = new ArrayList<>();
    final Set<BatchParentPlan> touched = new LinkedHashSet<>();
    final List<CategoryBatchSkippedDto> skipped = new ArrayList<>();
    int createdSubs;

    void skip(String name, String parentName, boolean duplicateInRequest) {
        skipped.add(new CategoryBatchSkippedDto(name, parentName,
                duplicateInRequest ? CategoryBatchService.REASON_DUPLICATE : CategoryBatchService.REASON_EXISTS));
    }
}
