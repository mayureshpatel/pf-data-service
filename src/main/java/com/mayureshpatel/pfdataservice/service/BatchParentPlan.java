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

final class BatchParentPlan {
    final CategoryCreateRequest request;
    final boolean isNew;
    final Set<String> knownSubs;
    final Set<String> newSubKeys = new HashSet<>();
    final List<String> newSubNames = new ArrayList<>();
    Long id;

    private BatchParentPlan(CategoryCreateRequest request, Long id, boolean isNew, Set<String> knownSubs) {
        this.request = request;
        this.id = id;
        this.isNew = isNew;
        this.knownSubs = knownSubs;
    }

    static BatchParentPlan forNew(CategoryCreateRequest request) {
        return new BatchParentPlan(request, null, true, new HashSet<>());
    }

    static BatchParentPlan forExisting(Category category, Set<String> knownSubs) {
        CategoryCreateRequest request = CategoryCreateRequest.builder()
                .userId(category.getUserId()).name(category.getName()).type(category.getType())
                .color(category.getColor()).icon(category.getIcon()).build();
        return new BatchParentPlan(request, category.getId(), false, knownSubs);
    }

    String name() {
        return request.getName();
    }

    CategoryCreateRequest subRequest(Long userId, String subName) {
        String type = request.getType() == null ? CategoryBatchService.DEFAULT_TYPE : request.getType();
        return CategoryCreateRequest.builder()
                .userId(userId).name(subName).type(type).color(request.getColor()).icon(request.getIcon())
                .parentId(id).build();
    }
}
