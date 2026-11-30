package com.mayureshpatel.pfdataservice.mapper;

import com.mayureshpatel.pfdataservice.domain.category.Category;
import com.mayureshpatel.pfdataservice.domain.category.CategoryType;
import com.mayureshpatel.pfdataservice.dto.category.CategoryDto;

public final class CategoryDtoMapper {

    private CategoryDtoMapper() {
    }

    public static CategoryDto toDto(Category category) {
        if (category == null) return null;

        boolean hasParent = category.getParentId() != null && category.getParentId() != 0;
        CategoryDto parentDto = hasParent ? toParentDto(category) : null;

        return new CategoryDto(
                category.getId(),
                category.getUserId(),
                category.getName(),
                toType(category.getType()),
                parentDto,
                category.getIcon(),
                category.getColor()
        );
    }

    private static CategoryDto toParentDto(Category category) {
        return CategoryDto.builder()
                .id(category.getParentId())
                .userId(category.getParent().getUserId())
                .name(category.getParent().getName())
                .type(toType(category.getParent().getType()))
                .parent(null)
                .icon(category.getParent().getIcon())
                .color(category.getParent().getColor())
                .build();
    }

    private static CategoryType toType(String type) {
        return type != null ? CategoryType.fromValue(type) : null;
    }
}
