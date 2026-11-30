package com.mayureshpatel.pfdataservice.controller;

import com.mayureshpatel.pfdataservice.dto.transaction.TransactionRuleCoverageDto;
import com.mayureshpatel.pfdataservice.security.CustomUserDetails;
import com.mayureshpatel.pfdataservice.service.TransactionRuleCoverageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Transactions", description = "Querying, creating, updating, and deleting the authenticated user's transactions")
@RestController
@RequestMapping("/api/v1/transactions/rule-coverage")
@RequiredArgsConstructor
@Validated
public class TransactionRuleCoverageController {

    public static final int MAX_IDS = 200;

    private final TransactionRuleCoverageService transactionRuleCoverageService;

    @Operation(operationId = "getTransactionRuleCoverage", summary = "Get rule coverage for a page of transactions",
            description = "Says, for each given transaction the user owns, whether a category rule and whether a merchant rule covers its description")
    @ApiResponse(responseCode = "200", description = "Coverage returned (ids the user does not own are left out)")
    @ApiResponse(responseCode = "400", description = "No ids, or more than the allowed number")
    @GetMapping
    public ResponseEntity<List<TransactionRuleCoverageDto>> getCoverage(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestParam @NotEmpty @Size(max = MAX_IDS) List<Long> ids) {
        return ResponseEntity.ok(transactionRuleCoverageService.findCoverage(userDetails.getId(), ids));
    }
}
