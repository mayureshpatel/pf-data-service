package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.dto.report.networth.NetWorthGroupBy;
import com.mayureshpatel.pfdataservice.dto.report.networth.NetWorthGroupDto;
import com.mayureshpatel.pfdataservice.dto.report.networth.NetWorthStoryDto;
import com.mayureshpatel.pfdataservice.repository.transaction.NetWorthRepository.StoryFlows;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class NetWorthGroupBuilder {

    private static final String ASSET = "ASSET";
    private static final String DEBT = "DEBT";

    private NetWorthGroupBuilder() {
    }

    record Context(List<LocalDate> monthEnds, LocalDate openingEnd, LocalDate asOfEnd, LocalDate comparisonMonthEnd) {
    }

    static List<NetWorthGroupDto> build(NetWorthGroupBy groupBy, List<Account> included, NetWorthBooks books, Context context,
                                        Map<Long, StoryFlows> stories) {
        Map<String, List<Account>> members = new LinkedHashMap<>();
        for (Account account : included) {
            String key = groupBy == NetWorthGroupBy.TYPE ? account.getType().getCode() : String.valueOf(account.getId());
            members.computeIfAbsent(key, k -> new ArrayList<>()).add(account);
        }
        Comparator<NetWorthGroupDto> assetsFirst = Comparator.comparing((NetWorthGroupDto g) -> DEBT.equals(g.kind()))
                .thenComparing(g -> DEBT.equals(g.kind()) ? g.balance() : g.balance().negate());
        return members.entrySet().stream()
                .map(e -> group(groupBy, e.getKey(), e.getValue(), books, context, stories))
                .sorted(assetsFirst)
                .toList();
    }

    private static NetWorthGroupDto group(NetWorthGroupBy groupBy, String key, List<Account> accounts, NetWorthBooks books,
                                          Context context, Map<Long, StoryFlows> stories) {
        Account first = accounts.get(0);
        boolean byType = groupBy == NetWorthGroupBy.TYPE;
        List<BigDecimal> series = context.monthEnds().stream().map(end -> books.sumOrNull(accounts, end)).toList();
        BigDecimal comparisonBalance = context.comparisonMonthEnd() == null ? null : books.sum(accounts, context.comparisonMonthEnd());
        return new NetWorthGroupDto(key, byType ? first.getType().getLabel() : first.getName(),
                first.getType().isAsset() ? ASSET : DEBT, first.getType().getCode(), accounts.size(),
                books.sum(accounts, context.asOfEnd()), books.sum(accounts, context.openingEnd()), comparisonBalance, series,
                byType ? null : story(first, books, context, stories.get(first.getId())));
    }

    private static NetWorthStoryDto story(Account account, NetWorthBooks books, Context context, StoryFlows flows) {
        BigDecimal opening = books.rawBalance(account, context.openingEnd());
        BigDecimal closing = books.rawBalance(account, context.monthEnds().get(context.monthEnds().size() - 1));
        StoryFlows shown = flows == null ? new StoryFlows(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO) : flows;
        BigDecimal interestAndAdjustments = closing.subtract(opening).subtract(shown.deposits()).add(shown.withdrawals().abs());
        return new NetWorthStoryDto(opening, closing, shown.deposits(), shown.withdrawals(), interestAndAdjustments);
    }
}
