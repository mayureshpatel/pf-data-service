package com.mayureshpatel.pfdataservice.dto.category;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CategoryBatchGroup(
        @Size(max = CategoryBatchRequest.MAX_NAME_LENGTH,
                message = "Category name '${validatedValue}' must be at most 50 characters.")
        String name,
        @Size(max = 20, message = "Category type must be less than 20 characters.")
        String type,
        @Size(max = 20, message = "Category color must be less than 20 characters.")
        String color,
        @Size(max = 50, message = "Category icon must be less than 50 characters.")
        String icon,
        List<@Size(max = CategoryBatchRequest.MAX_NAME_LENGTH,
                message = "Category name '${validatedValue}' must be at most 50 characters.") String> subcategories,
        @Positive(message = "Parent ID must be a positive number.")
        Long parentId
) {

    public CategoryBatchGroup(String name, String type, String color, String icon, List<String> subcategories) {
        this(name, type, color, icon, subcategories, null);
    }

    @JsonIgnore
    @AssertTrue(message = "Category name cannot be blank.")
    public boolean isNamedUnlessAddingToAParent() {
        return parentId != null || (name != null && !name.isBlank());
    }
}
