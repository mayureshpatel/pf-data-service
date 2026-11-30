package com.mayureshpatel.pfdataservice.domain.transaction;

import java.time.LocalDate;
import java.util.Locale;

public enum Frequency {
    WEEKLY,
    BI_WEEKLY,
    MONTHLY,
    QUARTERLY,
    YEARLY;

    public static Frequency fromCode(String code) {
        return Frequency.valueOf(code.toUpperCase(Locale.ROOT));
    }

    public LocalDate advance(LocalDate date) {
        return switch (this) {
            case WEEKLY -> date.plusWeeks(1);
            case BI_WEEKLY -> date.plusWeeks(2);
            case MONTHLY -> date.plusMonths(1);
            case QUARTERLY -> date.plusMonths(3);
            case YEARLY -> date.plusYears(1);
        };
    }
}
