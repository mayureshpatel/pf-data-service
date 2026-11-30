package com.mayureshpatel.pfdataservice.dto.report.networth;

import java.time.LocalDate;
import java.util.List;

public record NetWorthBreakdownDto(List<NetWorthPointDto> points, NetWorthPointDto opening, LocalDate asOf,
                                   NetWorthSummaryDto summary, NetWorthMovedDto moved,
                                   NetWorthComparisonDto comparison, List<NetWorthGroupDto> groups) {
}
