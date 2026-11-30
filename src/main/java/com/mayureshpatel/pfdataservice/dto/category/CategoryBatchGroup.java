package com.mayureshpatel.pfdataservice.dto.category;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CategoryBatchGroup(
        @NotBlank(message = "Category name cannot be blank.")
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
                message = "Category name '${validatedValue}' must be at most 50 characters.") String> subcategories
) {
}
