package com.mayureshpatel.pfdataservice.controller;

import com.mayureshpatel.pfdataservice.dto.RuleChangePreviewDto;
import com.mayureshpatel.pfdataservice.dto.category.CategoryRuleApplyRequest;
import com.mayureshpatel.pfdataservice.dto.category.CategoryRuleApplyResultDto;
import com.mayureshpatel.pfdataservice.dto.category.CategoryRuleCreateRequest;
import com.mayureshpatel.pfdataservice.dto.category.CategoryRuleDto;
import com.mayureshpatel.pfdataservice.dto.category.CategoryRuleUpdateRequest;
import com.mayureshpatel.pfdataservice.dto.category.RuleMatchPreviewDto;
import com.mayureshpatel.pfdataservice.dto.category.RuleMatchPreviewRequest;
import com.mayureshpatel.pfdataservice.security.CustomUserDetails;
import com.mayureshpatel.pfdataservice.service.CategoryRuleService;
import com.mayureshpatel.pfdataservice.service.RuleMatchPreviewService;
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

@Tag(name = "Category Rules", description = "Auto-categorization rules and their apply/preview flow")
@RestController
@RequestMapping("/api/v1/category-rules")
@RequiredArgsConstructor
public class CategoryRuleController {

    private final CategoryRuleService categoryRuleService;
    private final RuleMatchPreviewService ruleMatchPreviewService;

    @Operation(summary = "List category rules", description = "Returns the authenticated user's category rules")
    @ApiResponse(responseCode = "200", description = "Rules returned (possibly empty)")
    @GetMapping
    public ResponseEntity<List<CategoryRuleDto>> getRules(@AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(categoryRuleService.getRules(userDetails.getId()));
    }

    @Operation(summary = "Create a category rule", description = "Creates a new category rule for the authenticated user")
    @ApiResponse(responseCode = "200", description = "Rule created, id returned")
    @PostMapping
    public ResponseEntity<Long> createRule(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid CategoryRuleCreateRequest request) {
        return ResponseEntity.ok(categoryRuleService.createRule(userDetails.getId(), request));
    }

    @Operation(operationId = "createCategoryRuleAndApply", summary = "Create a category rule and apply it to chosen transactions",
            description = "Creates the rule and sets its category on the chosen transactions, overwriting existing categories; all or nothing, and only the chosen transactions change")
    @ApiResponse(responseCode = "200", description = "Rule created and applied; previous categories returned for undo")
    @ApiResponse(responseCode = "403", description = "A chosen transaction or the category is not the user's; nothing changed")
    @PostMapping("/create-and-apply")
    public ResponseEntity<CategoryRuleApplyResultDto> createAndApply(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid CategoryRuleApplyRequest request) {
        return ResponseEntity.ok(categoryRuleService.createAndApply(userDetails.getId(), request));
    }

    @Operation(summary = "Update a category rule", description = "Updates a category rule owned by the authenticated user")
    @ApiResponse(responseCode = "200", description = "Rule updated, id returned")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this rule")
    @PutMapping
    @PreAuthorize("@ss.isRuleOwner(#request.id, principal)")
    public ResponseEntity<Integer> updateRule(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid CategoryRuleUpdateRequest request) {
        return ResponseEntity.ok(categoryRuleService.updateRule(userDetails.getId(), request));
    }

    @Operation(summary = "Preview applying rules", description = "Shows which transactions would be recategorized if the rule set were applied, without changing anything")
    @ApiResponse(responseCode = "200", description = "Preview returned (possibly empty)")
    @GetMapping("/preview")
    public ResponseEntity<List<RuleChangePreviewDto>> previewApply(@AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(categoryRuleService.previewApply(userDetails.getId()));
    }

    @Operation(summary = "Preview a draft rule's matches", description = "Shows which transactions a draft rule would match and whether it would categorize each, lose to another rule, or leave it alone; read-only")
    @ApiResponse(responseCode = "200", description = "Preview returned (possibly empty)")
    @ApiResponse(responseCode = "400", description = "Validation failed, for example a blank keyword or more than 20 keywords")
    @ApiResponse(responseCode = "404", description = "ruleId is not one of the authenticated user's rules")
    @PostMapping("/match-preview")
    public ResponseEntity<RuleMatchPreviewDto> matchPreview(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid RuleMatchPreviewRequest request) {
        return ResponseEntity.ok(ruleMatchPreviewService.preview(userDetails.getId(), request));
    }

    @Operation(summary = "Apply rules", description = "Applies the current rule set, recategorizing matching transactions")
    @ApiResponse(responseCode = "200", description = "Rules applied")
    @PostMapping("/apply")
    public ResponseEntity<Void> applyRules(@AuthenticationPrincipal CustomUserDetails userDetails) {
        categoryRuleService.applyRules(userDetails.getId());
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "Delete a category rule", description = "Deletes a category rule owned by the authenticated user")
    @ApiResponse(responseCode = "204", description = "Rule deleted")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this rule")
    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.isRuleOwner(#id, principal)")
    public ResponseEntity<Void> deleteRule(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable Long id) {
        categoryRuleService.deleteRule(userDetails.getId(), id);
        return ResponseEntity.noContent().build();
    }
}
