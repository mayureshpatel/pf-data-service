package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.category.Category;
import com.mayureshpatel.pfdataservice.domain.category.CategoryType;
import com.mayureshpatel.pfdataservice.dto.category.CategoryBatchGroup;
import com.mayureshpatel.pfdataservice.dto.category.CategoryBatchRequest;
import com.mayureshpatel.pfdataservice.dto.category.CategoryBatchResultDto;
import com.mayureshpatel.pfdataservice.dto.category.CategoryBatchSkippedDto;
import com.mayureshpatel.pfdataservice.dto.category.CategoryCreateRequest;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.repository.category.CategoryRepository;
import com.mayureshpatel.pfdataservice.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CategoryBatchService {

    static final String REASON_EXISTS = "Already exists";
    static final String REASON_DUPLICATE = "Duplicate in request";
    static final String DEFAULT_TYPE = CategoryType.EXPENSE.name();

    private final CategoryRepository categoryRepository;
    private final UserRepository userRepository;

    @Transactional
    public CategoryBatchResultDto createBatch(Long userId, CategoryBatchRequest request) {
        CategoryBatchValidator.validate(request);
        userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        BatchState state = new BatchState();
        indexExisting(categoryRepository.findByUserId(userId), state);
        request.groups().forEach(group -> planGroup(userId, group, state));
        insertPlanned(userId, state);

        int createdParents = state.newParents.size();
        return new CategoryBatchResultDto(createdParents + state.createdSubs, createdParents, state.createdSubs,
                state.skipped);
    }

    private void planGroup(Long userId, CategoryBatchGroup group, BatchState state) {
        if (group.parentId() != null) {
            planUnderParent(group, state);
            return;
        }
        String parentName = group.name().trim();
        BatchParentPlan parent = state.parentsByName.get(key(parentName));

        if (parent == null) {
            parent = BatchParentPlan.forNew(newParent(userId, group, parentName));
            state.parentsByName.put(key(parentName), parent);
            state.newParents.add(parent);
        } else {
            state.skip(parentName, null, parent.isNew);
        }
        state.touched.add(parent);
        planSubs(parent, group, state);
    }

    private void planUnderParent(CategoryBatchGroup group, BatchState state) {
        BatchParentPlan parent = state.parentsById.get(group.parentId());
        if (parent == null) {
            throw state.subcategoryIds.contains(group.parentId())
                    ? new IllegalArgumentException("A subcategory cannot be a parent.")
                    : new ResourceNotFoundException("Parent category not found");
        }
        state.touched.add(parent);
        planSubs(parent, group, state);
    }

    private void planSubs(BatchParentPlan parent, CategoryBatchGroup group, BatchState state) {
        for (String raw : group.subcategories() == null ? List.<String>of() : group.subcategories()) {
            if (raw != null && !raw.isBlank()) {
                planSub(parent, raw.trim(), state);
            }
        }
    }

    private void planSub(BatchParentPlan parent, String subName, BatchState state) {
        String subKey = key(subName);
        if (!parent.knownSubs.add(subKey)) {
            state.skip(subName, parent.name(), parent.newSubKeys.contains(subKey));
            return;
        }
        parent.newSubKeys.add(subKey);
        parent.newSubNames.add(subName);
        state.createdSubs++;
    }

    private void insertPlanned(Long userId, BatchState state) {
        if (!state.newParents.isEmpty()) {
            Map<String, Long> idsByName = new HashMap<>();
            categoryRepository.insertAll(state.newParents.stream().map(plan -> plan.request).toList())
                    .forEach(row -> idsByName.put(key(row.getName()), row.getId()));
            state.newParents.forEach(plan -> plan.id = idsByName.get(key(plan.name())));
        }

        List<CategoryCreateRequest> subs = new ArrayList<>();
        for (BatchParentPlan plan : state.touched) {
            plan.newSubNames.forEach(name -> subs.add(plan.subRequest(userId, name)));
        }
        if (!subs.isEmpty()) {
            categoryRepository.insertAll(subs);
        }
    }

    private void indexExisting(List<Category> existing, BatchState state) {
        Map<Long, Set<String>> subNamesByParent = new HashMap<>();
        for (Category category : existing) {
            if (category.isSubCategory()) {
                subNamesByParent.computeIfAbsent(category.getParentId(), id -> new HashSet<>())
                        .add(key(category.getName()));
            }
        }
        for (Category category : existing) {
            if (category.isSubCategory()) {
                state.subcategoryIds.add(category.getId());
                continue;
            }
            BatchParentPlan plan = BatchParentPlan.forExisting(category,
                    subNamesByParent.computeIfAbsent(category.getId(), id -> new HashSet<>()));
            state.parentsByName.putIfAbsent(key(category.getName()), plan);
            state.parentsById.put(category.getId(), plan);
        }
    }

    private CategoryCreateRequest newParent(Long userId, CategoryBatchGroup group, String name) {
        String type = group.type() == null || group.type().isBlank() ? DEFAULT_TYPE : group.type().trim();
        return CategoryCreateRequest.builder()
                .userId(userId).name(name).type(type).color(group.color()).icon(group.icon()).build();
    }

    private static String key(String name) {
        return name.trim().toLowerCase(Locale.ROOT);
    }
}
