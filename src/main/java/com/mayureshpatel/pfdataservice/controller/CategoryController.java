package com.mayureshpatel.pfdataservice.controller;

import com.mayureshpatel.pfdataservice.dto.category.CategoryBatchRequest;
import com.mayureshpatel.pfdataservice.dto.category.CategoryBatchResultDto;
import com.mayureshpatel.pfdataservice.dto.category.CategoryCreateRequest;
import com.mayureshpatel.pfdataservice.dto.category.CategoryDto;
import com.mayureshpatel.pfdataservice.dto.category.CategoryUpdateRequest;
import com.mayureshpatel.pfdataservice.security.CustomUserDetails;
import com.mayureshpatel.pfdataservice.service.CategoryBatchService;
import com.mayureshpatel.pfdataservice.service.CategoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "Categories", description = "The authenticated user's category hierarchy")
@RestController
@RequestMapping("/api/v1/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;
    private final CategoryBatchService categoryBatchService;

    @Operation(summary = "List categories", description = "Returns all categories for the authenticated user, flat")
    @ApiResponse(responseCode = "200", description = "Categories returned (possibly empty)")
    @GetMapping
    public ResponseEntity<List<CategoryDto>> getCategories(@AuthenticationPrincipal CustomUserDetails userDetails) {
        List<CategoryDto> categories = categoryService.getCategoriesByUserId(userDetails.getId());
        return ResponseEntity.ok(categories);
    }

    @Operation(summary = "List parent categories", description = "Returns only the user's top-level categories")
    @ApiResponse(responseCode = "200", description = "Parent categories returned (possibly empty)")
    @GetMapping("/parents")
    public ResponseEntity<List<CategoryDto>> getParentCategories(
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(categoryService.getParentCategories(userDetails.getId()));
    }

    @Operation(summary = "List subcategories", description = "Returns only the user's subcategories")
    @ApiResponse(responseCode = "200", description = "Subcategories returned (possibly empty)")
    @GetMapping("/children")
    public ResponseEntity<List<CategoryDto>> getChildCategories(
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(categoryService.getChildCategories(userDetails.getId()));
    }

    @Operation(summary = "Create a category", description = "Creates a new category for the authenticated user")
    @ApiResponse(responseCode = "201", description = "Category created, id returned")
    @PostMapping
    public ResponseEntity<Integer> createCategory(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid CategoryCreateRequest request) {
        return ResponseEntity.status(201).body(categoryService.createCategory(userDetails.getId(), request));
    }

    @Operation(operationId = "createCategoriesBatch", summary = "Create categories in a batch",
            description = "Creates parents with their subcategories in one atomic call; existing names are skipped and reported")
    @ApiResponse(responseCode = "200", description = "Batch processed, counts and skipped names returned")
    @ApiResponse(responseCode = "400", description = "Validation failed (empty, blank or over-long names, too many names)")
    @PostMapping("/batch")
    public ResponseEntity<CategoryBatchResultDto> createCategoriesBatch(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid CategoryBatchRequest request) {
        return ResponseEntity.ok(categoryBatchService.createBatch(userDetails.getId(), request));
    }

    @Operation(summary = "Update a category", description = "Updates a category owned by the authenticated user")
    @ApiResponse(responseCode = "200", description = "Category updated, id returned")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this category")
    @PutMapping
    @PreAuthorize("@ss.isCategoryOwner(#request.id, principal)")
    public ResponseEntity<Integer> updateCategory(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid CategoryUpdateRequest request) {
        return ResponseEntity.ok(categoryService.updateCategory(userDetails.getId(), request));
    }

    @Operation(summary = "Delete a category", description = "Deletes a category owned by the authenticated user")
    @ApiResponse(responseCode = "200", description = "Rows-deleted count returned")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this category")
    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.isCategoryOwner(#id, principal)")
    public ResponseEntity<Integer> deleteCategory(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable Long id) {
        return ResponseEntity.ok(categoryService.deleteCategory(userDetails.getId(), id));
    }
}
