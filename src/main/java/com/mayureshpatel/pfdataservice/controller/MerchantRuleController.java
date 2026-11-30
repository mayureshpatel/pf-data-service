package com.mayureshpatel.pfdataservice.controller;

import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleApplyRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleApplyResultDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleChangePreviewDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleCoverageDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleCoverageRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleCreateRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleMatchPreviewDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleMatchPreviewRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleUpdateRequest;
import com.mayureshpatel.pfdataservice.security.CustomUserDetails;
import com.mayureshpatel.pfdataservice.service.MerchantRuleApplyService;
import com.mayureshpatel.pfdataservice.service.MerchantRuleCoverageService;
import com.mayureshpatel.pfdataservice.service.MerchantRuleMatchPreviewService;
import com.mayureshpatel.pfdataservice.service.MerchantRuleService;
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

@Tag(name = "Merchant Rules", description = "Keyword rules that point at a merchant")
@RestController
@RequestMapping("/api/v1/merchant-rules")
@RequiredArgsConstructor
public class MerchantRuleController {

    private final MerchantRuleService merchantRuleService;
    private final MerchantRuleMatchPreviewService merchantRuleMatchPreviewService;
    private final MerchantRuleApplyService merchantRuleApplyService;
    private final MerchantRuleCoverageService merchantRuleCoverageService;

    @Operation(operationId = "getMerchantRules", summary = "List merchant rules", description = "Returns the authenticated user's merchant rules in priority order, each with matchedDescriptionCount and matchedTransactionCount; with merchantId, only that merchant's rules, each also with its losses: where import would give some of its matches to another merchant, and why")
    @ApiResponse(responseCode = "200", description = "Rules returned (possibly empty)")
    @ApiResponse(responseCode = "404", description = "merchantId is not the authenticated user's")
    @GetMapping
    public ResponseEntity<List<MerchantRuleDto>> getRules(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestParam(required = false) Long merchantId) {
        if (merchantId != null) {
            return ResponseEntity.ok(merchantRuleService.getRulesForMerchant(userDetails.getId(), merchantId));
        }
        return ResponseEntity.ok(merchantRuleService.getRules(userDetails.getId()));
    }

    @Operation(operationId = "createMerchantRule", summary = "Create a merchant rule", description = "Creates a new merchant rule for the authenticated user")
    @ApiResponse(responseCode = "200", description = "Rule created, id returned")
    @ApiResponse(responseCode = "400", description = "Validation failed, for example a blank keyword or more than 20 keywords")
    @ApiResponse(responseCode = "404", description = "The merchant does not exist or is not the authenticated user's")
    @PostMapping
    public ResponseEntity<Long> createRule(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid MerchantRuleCreateRequest request) {
        return ResponseEntity.ok(merchantRuleService.createRule(userDetails.getId(), request));
    }

    @Operation(operationId = "createMerchantRuleAndApply", summary = "Create a merchant rule and apply it to chosen transactions",
            description = "Creates the rule and sets its merchant on the chosen transactions, overwriting existing merchants; all or nothing, and only the chosen transactions change")
    @ApiResponse(responseCode = "200", description = "Rule created and applied; previous merchants returned for undo")
    @ApiResponse(responseCode = "400", description = "Validation failed, for example no transactions or a blank keyword")
    @ApiResponse(responseCode = "403", description = "A chosen transaction is not the user's; nothing changed")
    @ApiResponse(responseCode = "404", description = "The merchant does not exist or is not the authenticated user's")
    @PostMapping("/create-and-apply")
    public ResponseEntity<MerchantRuleApplyResultDto> createAndApply(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid MerchantRuleApplyRequest request) {
        return ResponseEntity.ok(merchantRuleService.createAndApply(userDetails.getId(), request));
    }

    @Operation(operationId = "updateMerchantRule", summary = "Update a merchant rule", description = "Updates a merchant rule owned by the authenticated user")
    @ApiResponse(responseCode = "200", description = "Rule updated, rows affected returned")
    @ApiResponse(responseCode = "400", description = "Validation failed")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this rule")
    @ApiResponse(responseCode = "404", description = "The merchant does not exist or is not the authenticated user's")
    @PutMapping
    @PreAuthorize("@ss.isMerchantRuleOwner(#request.id, principal)")
    public ResponseEntity<Integer> updateRule(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid MerchantRuleUpdateRequest request) {
        return ResponseEntity.ok(merchantRuleService.updateRule(userDetails.getId(), request));
    }

    @Operation(operationId = "deleteMerchantRule", summary = "Delete a merchant rule", description = "Deletes a merchant rule owned by the authenticated user")
    @ApiResponse(responseCode = "204", description = "Rule deleted")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this rule")
    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.isMerchantRuleOwner(#id, principal)")
    public ResponseEntity<Void> deleteRule(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable Long id) {
        merchantRuleService.deleteRule(userDetails.getId(), id);
        return ResponseEntity.noContent().build();
    }

    @Operation(operationId = "merchantRuleCoverage", summary = "Check which descriptions a merchant's rules already win", description = "For each description, whether the rule import would pick for it points at this merchant; read-only")
    @ApiResponse(responseCode = "200", description = "Coverage returned (possibly empty)")
    @ApiResponse(responseCode = "400", description = "Validation failed, for example no descriptions or more than 5000")
    @ApiResponse(responseCode = "404", description = "merchantId is not the authenticated user's")
    @PostMapping("/coverage")
    public ResponseEntity<MerchantRuleCoverageDto> coverage(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid MerchantRuleCoverageRequest request) {
        return ResponseEntity.ok(merchantRuleCoverageService.coverage(userDetails.getId(), request));
    }

    @Operation(operationId = "matchMerchantRulePreview", summary = "Preview a draft merchant rule's matches", description = "Shows which transactions a draft merchant rule would match and whether it would assign a merchant, lose to another rule, or leave the transaction alone; read-only")
    @ApiResponse(responseCode = "200", description = "Preview returned (possibly empty)")
    @ApiResponse(responseCode = "400", description = "Validation failed, for example a blank keyword or more than 20 keywords")
    @ApiResponse(responseCode = "404", description = "ruleId or merchantId is not the authenticated user's")
    @PostMapping("/match-preview")
    public ResponseEntity<MerchantRuleMatchPreviewDto> matchPreview(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid MerchantRuleMatchPreviewRequest request) {
        return ResponseEntity.ok(merchantRuleMatchPreviewService.preview(userDetails.getId(), request));
    }

    @Operation(operationId = "previewMerchantRuleApply", summary = "Preview applying merchant rules", description = "Lists the merchant-less transactions the current rules would give a merchant, and the rule that decided each; read-only")
    @ApiResponse(responseCode = "200", description = "Preview returned (possibly empty)")
    @GetMapping("/preview")
    public ResponseEntity<List<MerchantRuleChangePreviewDto>> previewApply(@AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(merchantRuleApplyService.preview(userDetails.getId()));
    }

    @Operation(operationId = "applyMerchantRules", summary = "Apply merchant rules", description = "Gives a merchant to the merchant-less transactions the current rules match and returns how many changed; never touches a transaction that already has a merchant")
    @ApiResponse(responseCode = "200", description = "Rules applied, number of changed transactions returned")
    @PostMapping("/apply")
    public ResponseEntity<Integer> applyRules(@AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(merchantRuleApplyService.apply(userDetails.getId()));
    }
}
