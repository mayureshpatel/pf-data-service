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

/**
 * Rules that point keywords at one of the user's merchants (PF-904), so a chain can be
 * recognized from any store's description. This controller covers storage only: list, create,
 * update and delete, plus the read-only match preview of a draft rule (PF-905), and previewing and
 * applying the saved rules to existing transactions (PF-907).
 */
@Tag(name = "Merchant Rules", description = "Keyword rules that point at a merchant")
@RestController
@RequestMapping("/api/v1/merchant-rules")
@RequiredArgsConstructor
public class MerchantRuleController {

    private final MerchantRuleService merchantRuleService;
    private final MerchantRuleMatchPreviewService merchantRuleMatchPreviewService;
    private final MerchantRuleApplyService merchantRuleApplyService;
    private final MerchantRuleCoverageService merchantRuleCoverageService;

    /**
     * Returns the authenticated user's merchant rules, in rule priority order, each with its match
     * counts (PF-981; the full list since PF-985). With {@code merchantId}, only that merchant's
     * rules, each also with its losses to other merchants (PF-985).
     *
     * @param userDetails the authenticated user
     * @param merchantId  optional merchant to list the rules of, with their losses as well as match counts
     * @return the user's rules
     */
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

    /**
     * Creates a new merchant rule.
     *
     * @param userDetails the authenticated user
     * @param request     the rule to create
     * @return the new rule's generated id
     */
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

    /**
     * Creates a merchant rule and applies it, in one all-or-nothing step, to the transactions the
     * user chose, overwriting any merchant they have (PF-921).
     *
     * @param userDetails the authenticated user
     * @param request     the rule and the chosen transaction ids
     * @return the new rule's id and every changed transaction with its previous merchant
     */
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

    /**
     * Updates an existing merchant rule. Ownership-guarded: the rule's own id doesn't prove the
     * caller owns it, so this is checked separately from authentication.
     *
     * @param userDetails the authenticated user
     * @param request     the rule to update, including its id
     * @return the number of rows updated
     */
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

    /**
     * Deletes a merchant rule by id. Ownership-guarded the same way as {@link #updateRule}.
     *
     * @param userDetails the authenticated user
     * @param id          the rule id to delete
     * @return 204 once deleted
     */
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

    /**
     * Finds which of the given descriptions the merchant's saved rules already win, so the page
     * offers a new rule after a link only when one would add something (PF-984). Read-only; a POST
     * because the descriptions travel in the body.
     *
     * @param userDetails the authenticated user
     * @param request     the merchant and the descriptions just linked to it
     * @return the covered descriptions and the rules that win them
     */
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

    /**
     * Previews which of the user's transactions a draft merchant rule would match and what would
     * happen to each, without saving or changing anything. A POST because the draft travels in
     * the body.
     *
     * @param userDetails the authenticated user
     * @param request     the draft rule; {@code ruleId} is set when editing a saved rule
     * @return the match counts and up to 50 matching rows
     */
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

    /**
     * Lists the changes applying the user's merchant rules would make to transactions that have
     * no merchant, without changing anything.
     *
     * @param userDetails the authenticated user
     * @return the transactions that would get a merchant, and the rule that decided each
     */
    @Operation(operationId = "previewMerchantRuleApply", summary = "Preview applying merchant rules", description = "Lists the merchant-less transactions the current rules would give a merchant, and the rule that decided each; read-only")
    @ApiResponse(responseCode = "200", description = "Preview returned (possibly empty)")
    @GetMapping("/preview")
    public ResponseEntity<List<MerchantRuleChangePreviewDto>> previewApply(@AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(merchantRuleApplyService.preview(userDetails.getId()));
    }

    /**
     * Applies the user's merchant rules to transactions that have no merchant, in one batch.
     * Transactions that already have a merchant or a linked description are never changed.
     *
     * @param userDetails the authenticated user
     * @return the number of transactions that got a merchant
     */
    @Operation(operationId = "applyMerchantRules", summary = "Apply merchant rules", description = "Gives a merchant to the merchant-less transactions the current rules match and returns how many changed; never touches a transaction that already has a merchant")
    @ApiResponse(responseCode = "200", description = "Rules applied, number of changed transactions returned")
    @PostMapping("/apply")
    public ResponseEntity<Integer> applyRules(@AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(merchantRuleApplyService.apply(userDetails.getId()));
    }
}
