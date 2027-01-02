package com.mayureshpatel.pfdataservice.controller;

import com.mayureshpatel.pfdataservice.dto.budget.BudgetCreateRequest;
import com.mayureshpatel.pfdataservice.dto.budget.BudgetDto;
import com.mayureshpatel.pfdataservice.dto.budget.BudgetStatusDto;
import com.mayureshpatel.pfdataservice.dto.budget.BudgetUpdateRequest;
import com.mayureshpatel.pfdataservice.security.CustomUserDetails;
import com.mayureshpatel.pfdataservice.service.BudgetService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@Tag(name = "Budgets", description = "The authenticated user's budgets and their status")
@Validated
@RestController
@RequestMapping("/api/v1/budgets")
@RequiredArgsConstructor
public class BudgetController {

    private final BudgetService budgetService;

    @Operation(summary = "List budgets for a period", description = "Returns the user's budgets for a month/year, defaulting to the current month")
    @ApiResponse(responseCode = "200", description = "Budgets returned (possibly empty)")
    @GetMapping
    public ResponseEntity<List<BudgetDto>> getBudgets(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestParam(required = false) @Min(1) @Max(12) Integer month,
            @RequestParam(required = false) @Min(2000) Integer year) {

        int monthValue = (month != null) ? month : LocalDate.now().getMonthValue();
        int yearValue = (year != null) ? year : LocalDate.now().getYear();

        return ResponseEntity.ok(budgetService.getBudgets(userDetails.getId(), monthValue, yearValue));
    }

    @Operation(summary = "Get budget status for a period", description = "Allocated vs. spent for each budget in a month/year, defaulting to the current month")
    @ApiResponse(responseCode = "200", description = "Budget statuses returned (possibly empty)")
    @GetMapping("/status")
    public ResponseEntity<List<BudgetStatusDto>> getBudgetStatus(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestParam(required = false) @Min(1) @Max(12) Integer month,
            @RequestParam(required = false) @Min(2000) Integer year) {

        int monthValue = (month != null) ? month : LocalDate.now().getMonthValue();
        int yearValue = (year != null) ? year : LocalDate.now().getYear();

        return ResponseEntity.ok(budgetService.getBudgetStatus(userDetails.getId(), monthValue, yearValue));
    }

    @Operation(summary = "List all budgets", description = "Returns a page of the user's budgets across all periods, most recent first")
    @ApiResponse(responseCode = "200", description = "Budgets returned (possibly empty)")
    @GetMapping("/all")
    public ResponseEntity<Page<BudgetDto>> getAllBudgets(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(budgetService.getAllBudgets(userDetails.getId(), pageable));
    }

    @Operation(summary = "Create a budget", description = "Creates a new budget for a category and period")
    @ApiResponse(responseCode = "201", description = "Budget created, id returned")
    @ApiResponse(responseCode = "409", description = "A budget already exists for this category and month; the body has code BUDGET_EXISTS")
    @PostMapping
    public ResponseEntity<Integer> createBudget(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid BudgetCreateRequest request) {
        return ResponseEntity.status(201).body(budgetService.create(userDetails.getId(), request));
    }

    @Operation(summary = "Update a budget", description = "Updates a budget owned by the authenticated user")
    @ApiResponse(responseCode = "200", description = "Budget updated, id returned")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this budget")
    @PutMapping
    @PreAuthorize("@ss.isBudgetOwner(#request.id, principal)")
    public ResponseEntity<Integer> updateBudget(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid BudgetUpdateRequest request
    ) {
        return ResponseEntity.ok(budgetService.update(userDetails.getId(), request));
    }

    @Operation(summary = "Delete a budget", description = "Deletes a budget owned by the authenticated user")
    @ApiResponse(responseCode = "204", description = "Budget deleted")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this budget")
    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.isBudgetOwner(#id, principal)")
    public ResponseEntity<Void> deleteBudget(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable Long id) {
        budgetService.delete(userDetails.getId(), id);
        return ResponseEntity.noContent().build();
    }
}
