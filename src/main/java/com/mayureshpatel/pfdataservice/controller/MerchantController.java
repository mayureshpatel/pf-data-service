package com.mayureshpatel.pfdataservice.controller;

import com.mayureshpatel.pfdataservice.domain.merchant.MerchantListFilter;
import com.mayureshpatel.pfdataservice.dto.merchant.DescriptionLinkCheckDto;
import com.mayureshpatel.pfdataservice.dto.merchant.DescriptionLinkCheckRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.DescriptionLinkResultDto;
import com.mayureshpatel.pfdataservice.dto.merchant.DescriptionLinkUndoResultDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantCreateRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantDescriptionLinkBulkCreateRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantDescriptionLinkCreateRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantDescriptionLinkDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantSuggestionDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantSuggestionRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantUpdateRequest;
import com.mayureshpatel.pfdataservice.security.CustomUserDetails;
import com.mayureshpatel.pfdataservice.service.DescriptionLinkService;
import com.mayureshpatel.pfdataservice.service.MerchantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Merchants", description = "The authenticated user's merchants")
@RestController
@RequestMapping("/api/v1/merchants")
@RequiredArgsConstructor
@Validated
public class MerchantController {

    private static final int DEFAULT_SUGGESTION_LIMIT = 5;

    private final MerchantService merchantService;
    private final DescriptionLinkService descriptionLinkService;

    @Operation(summary = "List merchants", description = "Returns a page of merchants for the authenticated user, optionally filtered by a search term and one work filter (no links, no rules, similar names). Each carries its link, rule and transaction counts and similar names")
    @ApiResponse(responseCode = "200", description = "Merchants returned (possibly empty)")
    @GetMapping
    public ResponseEntity<Page<MerchantDto>> getMerchants(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PageableDefault(sort = "name") Pageable pageable,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) MerchantListFilter filter
    ) {
        return ResponseEntity.ok(merchantService.getAllMerchants(userDetails.getId(), search, filter, pageable));
    }

    @Operation(summary = "Suggest merchants for group names", description = "Read-only. For each description group name, the authenticated user's merchants whose names share a word with it, best fit first")
    @ApiResponse(responseCode = "200", description = "Suggestions returned, one entry per name in order")
    @ApiResponse(responseCode = "400", description = "More than 100 names, a null or too-long name, or a limit outside 1 to 20")
    @PostMapping("/suggestions")
    public ResponseEntity<List<MerchantSuggestionDto>> suggestMerchants(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid MerchantSuggestionRequest request
    ) {
        int limit = request.limit() != null ? request.limit() : DEFAULT_SUGGESTION_LIMIT;
        return ResponseEntity.ok(merchantService.suggestMerchants(userDetails.getId(), request.names(), limit));
    }

    @Operation(summary = "Create a merchant", description = "Creates a new merchant owned by the authenticated user")
    @ApiResponse(responseCode = "200", description = "Merchant created, new id returned")
    @PostMapping
    public ResponseEntity<Long> createMerchant(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid MerchantCreateRequest request
    ) {
        return ResponseEntity.ok(merchantService.createMerchant(userDetails.getId(), request));
    }

    @Operation(summary = "Update a merchant", description = "Updates the name and location of a merchant owned by the authenticated user")
    @ApiResponse(responseCode = "200", description = "Merchant updated, rows-affected count returned")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this merchant")
    @PutMapping
    @PreAuthorize("@ss.isMerchantOwner(#request.id, principal)")
    public ResponseEntity<Integer> updateMerchant(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid MerchantUpdateRequest request
    ) {
        return ResponseEntity.ok(merchantService.updateMerchant(userDetails.getId(), request));
    }

    @Operation(summary = "Delete a merchant", description = "Deletes a merchant owned by the authenticated user")
    @ApiResponse(responseCode = "204", description = "Merchant deleted")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this merchant")
    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.isMerchantOwner(#id, principal)")
    public ResponseEntity<Void> deleteMerchant(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable Long id
    ) {
        merchantService.deleteMerchant(userDetails.getId(), id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "List a merchant's description links", description = "Returns every raw transaction description linked to a merchant owned by the authenticated user")
    @ApiResponse(responseCode = "200", description = "Description links returned (possibly empty)")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this merchant")
    @GetMapping("/{id}/description-links")
    @PreAuthorize("@ss.isMerchantOwner(#id, principal)")
    public ResponseEntity<List<MerchantDescriptionLinkDto>> getDescriptionLinks(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable Long id
    ) {
        return ResponseEntity.ok(merchantService.getDescriptionLinks(userDetails.getId(), id));
    }

    @Operation(summary = "Link a description to a merchant", description = "Creates or overwrites the link from a raw description to a merchant owned by the authenticated user, and fills that merchant in on existing transactions with the description and no merchant")
    @ApiResponse(responseCode = "200", description = "Description link recorded; the body lists what changed for undo")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this merchant")
    @PostMapping("/{id}/description-links")
    @PreAuthorize("@ss.isMerchantOwner(#id, principal)")
    public ResponseEntity<DescriptionLinkResultDto> addDescriptionLink(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable Long id,
            @RequestBody @Valid MerchantDescriptionLinkCreateRequest request
    ) {
        return ResponseEntity.ok(descriptionLinkService.linkDescriptions(userDetails.getId(), id, List.of(request.description())));
    }

    @Operation(summary = "Link many descriptions to a merchant", description = "Creates or overwrites the links from up to 500 raw descriptions to a merchant owned by the authenticated user, and fills that merchant in on existing transactions with those descriptions and no merchant, in one transaction")
    @ApiResponse(responseCode = "200", description = "Description links recorded; the body lists what changed for undo")
    @ApiResponse(responseCode = "400", description = "No descriptions, more than 500, or a blank or too-long description")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this merchant")
    @PostMapping("/{id}/description-links/bulk")
    @PreAuthorize("@ss.isMerchantOwner(#id, principal)")
    public ResponseEntity<DescriptionLinkResultDto> addDescriptionLinks(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable Long id,
            @RequestBody @Valid MerchantDescriptionLinkBulkCreateRequest request
    ) {
        return ResponseEntity.ok(descriptionLinkService.linkDescriptions(userDetails.getId(), id, request.descriptions()));
    }

    @Operation(summary = "Check descriptions for look-alikes before linking", description = "Flags selected descriptions with words the merchant's name lacks when another merchant or selected group claims those words")
    @ApiResponse(responseCode = "200", description = "Check done; the warnings may be empty")
    @ApiResponse(responseCode = "400", description = "No descriptions, more than 5000, or a null or too-long description")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this merchant")
    @PostMapping("/{id}/description-links/check")
    @PreAuthorize("@ss.isMerchantOwner(#id, principal)")
    public ResponseEntity<DescriptionLinkCheckDto> checkDescriptionLinks(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable Long id,
            @RequestBody @Valid DescriptionLinkCheckRequest request
    ) {
        return ResponseEntity.ok(descriptionLinkService.checkDescriptionLinks(userDetails.getId(), id, request.descriptions()));
    }

    @Operation(summary = "Undo a description link", description = "Reverses a link request from the result it returned, leaving anything changed since")
    @ApiResponse(responseCode = "200", description = "Undo applied; the body says what was restored and what was skipped")
    @ApiResponse(responseCode = "400", description = "The result is malformed, too large, or for a different merchant")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this merchant")
    @PostMapping("/{id}/description-links/undo")
    @PreAuthorize("@ss.isMerchantOwner(#id, principal)")
    public ResponseEntity<DescriptionLinkUndoResultDto> undoDescriptionLinks(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable Long id,
            @RequestBody @Valid DescriptionLinkResultDto result
    ) {
        if (!id.equals(result.merchantId())) {
            throw new IllegalArgumentException("The link result is for a different merchant.");
        }
        return ResponseEntity.ok(descriptionLinkService.undoLink(userDetails.getId(), result));
    }

    @Operation(summary = "Delete a description link", description = "Removes a single description link owned by the authenticated user; does not affect transactions already assigned that merchant")
    @ApiResponse(responseCode = "204", description = "Description link deleted")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this merchant")
    @DeleteMapping("/{id}/description-links/{linkId}")
    @PreAuthorize("@ss.isMerchantOwner(#id, principal)")
    public ResponseEntity<Void> deleteDescriptionLink(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable Long id,
            @PathVariable Long linkId
    ) {
        merchantService.deleteDescriptionLink(userDetails.getId(), linkId);
        return ResponseEntity.noContent().build();
    }
}
