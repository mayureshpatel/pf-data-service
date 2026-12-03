package com.mayureshpatel.pfdataservice.controller;

import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreRequest;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreResultDto;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreScopeRequest;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreTransactionDto;
import com.mayureshpatel.pfdataservice.dto.report.explore.ExploreTrendDto;
import com.mayureshpatel.pfdataservice.service.ExploreService;
import com.mayureshpatel.pfdataservice.service.ExploreToday;
import com.mayureshpatel.pfdataservice.service.NetWorthService;
import com.mayureshpatel.pfdataservice.dto.report.networth.NetWorthBreakdownDto;
import com.mayureshpatel.pfdataservice.dto.report.networth.NetWorthBreakdownRequest;
import com.mayureshpatel.pfdataservice.security.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@Tag(name = "Reports", description = "Report-oriented views over the authenticated user's data")
@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ExploreService exploreService;
    private final NetWorthService netWorthService;
    private final ExploreToday exploreToday;

    @Operation(summary = "Net worth breakdown", description = "Month-end assets, debts and net worth by account type or account, what moved net worth, and an optional comparison")
    @ApiResponse(responseCode = "200", description = "Breakdown returned")
    @ApiResponse(responseCode = "400", description = "The range is reversed, the account type is unknown, or the month is outside the range")
    @GetMapping("/net-worth/breakdown")
    public ResponseEntity<NetWorthBreakdownDto> getNetWorthBreakdown(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @ModelAttribute NetWorthBreakdownRequest request) {
        LocalDate today = LocalDate.now();
        return ResponseEntity.ok(netWorthService.breakdown(
                userDetails.getId(), request.startDateOrDefault(today), request.endDateOrDefault(today),
                request.groupByOrDefault(), request.accountIdsOrEmpty(), request.typeCode(),
                request.compareOrDefault(), request.measureOrDefault(), request.asOf(), today));
    }

    @Operation(summary = "Explore spending and income", description = "Any measure by any grouping under stacked filters, with an optional comparison period; transfers and adjustments are excluded")
    @ApiResponse(responseCode = "200", description = "Explorer result returned")
    @ApiResponse(responseCode = "400", description = "The measure cannot be grouped that way (net and savings rate group by time only), the range is out of bounds, or today is not within a day of the server's date")
    @GetMapping("/explore")
    public ResponseEntity<ExploreResultDto> explore(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @ModelAttribute ExploreRequest request) {
        return ResponseEntity.ok(exploreService.explore(
                userDetails.getId(), request.measure(), request.sideOrDefault(), request.groupBy(),
                request.startDate(), request.endDate(), request.compareOrDefault(), request.toFilter(),
                exploreToday.resolve(request.today())));
    }

    @Operation(summary = "Explore trend", description = "The chosen measure per day, week or month across the period, under the same filters as the explorer")
    @ApiResponse(responseCode = "200", description = "Trend returned")
    @ApiResponse(responseCode = "400", description = "The range is out of bounds or spans too many buckets, or today is not within a day of the server's date")
    @GetMapping("/explore/trend")
    public ResponseEntity<ExploreTrendDto> exploreTrend(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @ModelAttribute ExploreScopeRequest request) {
        return ResponseEntity.ok(exploreService.trend(
                userDetails.getId(), request.measure(), request.sideOrDefault(), request.startDate(), request.endDate(),
                request.compareOrDefault(), request.toFilter(), exploreToday.resolve(request.today())));
    }

    @Operation(summary = "Explore transactions", description = "The transactions behind an explorer number, newest first, under the same filters")
    @ApiResponse(responseCode = "200", description = "Transactions returned")
    @ApiResponse(responseCode = "400", description = "The range is out of bounds, or today is not within a day of the server's date")
    @GetMapping("/explore/transactions")
    public ResponseEntity<Page<ExploreTransactionDto>> exploreTransactions(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @ModelAttribute ExploreScopeRequest request,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(exploreService.transactions(
                userDetails.getId(), request.measure(), request.sideOrDefault(), request.startDate(), request.endDate(),
                request.toFilter(), page, size, exploreToday.resolve(request.today())));
    }
}
