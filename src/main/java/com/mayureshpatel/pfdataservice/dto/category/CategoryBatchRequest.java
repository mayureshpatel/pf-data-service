package com.mayureshpatel.pfdataservice.dto.category;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CategoryBatchRequest(
        @NotEmpty(message = "At least one category group is required.")
        @Size(max = MAX_GROUPS, message = "A batch can contain at most 50 category groups.")
        List<@NotNull(message = "A category group cannot be null.") @Valid CategoryBatchGroup> groups
) {

    public static final int MAX_GROUPS = 50;

    public static final int MAX_NAMES = 300;

    public static final int MAX_NAME_LENGTH = 50;

    @JsonIgnore
    public int totalNames() {
        if (groups == null) {
            return 0;
        }
        return groups.stream()
                .filter(group -> group != null)
                .mapToInt(group -> 1 + (group.subcategories() == null ? 0 : group.subcategories().size()))
                .sum();
    }

    @JsonIgnore
    @AssertTrue(message = "A batch can contain at most 300 category names in total.")
    public boolean isWithinNameLimit() {
        return totalNames() <= MAX_NAMES;
    }
}
