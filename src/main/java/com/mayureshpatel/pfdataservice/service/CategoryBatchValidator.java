package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.category.CategoryType;
import com.mayureshpatel.pfdataservice.dto.category.CategoryBatchGroup;
import com.mayureshpatel.pfdataservice.dto.category.CategoryBatchRequest;

final class CategoryBatchValidator {

    private CategoryBatchValidator() {
    }

    static void validate(CategoryBatchRequest request) {
        if (request == null || request.groups() == null || request.groups().isEmpty()) {
            throw new IllegalArgumentException("At least one category group is required.");
        }
        if (request.groups().size() > CategoryBatchRequest.MAX_GROUPS) {
            throw new IllegalArgumentException("A batch can contain at most "
                    + CategoryBatchRequest.MAX_GROUPS + " category groups.");
        }
        if (request.totalNames() > CategoryBatchRequest.MAX_NAMES) {
            throw new IllegalArgumentException("A batch can contain at most "
                    + CategoryBatchRequest.MAX_NAMES + " category names in total.");
        }
        request.groups().forEach(CategoryBatchValidator::validateGroup);
    }

    private static void validateGroup(CategoryBatchGroup group) {
        if (group == null || !group.isNamedUnlessAddingToAParent()) {
            throw new IllegalArgumentException("Category name cannot be blank.");
        }
        requireLength(group.name());
        if (group.subcategories() != null) {
            group.subcategories().forEach(CategoryBatchValidator::requireLength);
        }
        if (group.type() != null && !group.type().isBlank()) {
            CategoryType.fromValue(group.type().trim());
        }
    }

    private static void requireLength(String name) {
        if (name != null && name.trim().length() > CategoryBatchRequest.MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Category name '" + name.trim() + "' must be at most "
                    + CategoryBatchRequest.MAX_NAME_LENGTH + " characters.");
        }
    }
}
