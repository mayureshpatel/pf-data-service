package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.transaction.Frequency;
import com.mayureshpatel.pfdataservice.domain.transaction.RecurringCharge;
import com.mayureshpatel.pfdataservice.domain.transaction.RecurringTransaction;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.PriceChangeDto;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public final class RecurringProjection {

    static final BigDecimal BAND_PERCENT = new BigDecimal("0.20");

    static final BigDecimal BAND_MINIMUM = new BigDecimal("1.00");

    private static final BigDecimal PRICE_AGREEMENT = new BigDecimal("0.01");

    private static final int CADENCE_TOLERANCE_DIVISOR = 4;

    public record Projection(
            LocalDate lastChargeDate,
            BigDecimal lastChargeAmount,
            LocalDate projectedNextDate,
            boolean overdue,
            PriceChangeDto priceChange
    ) {
    }

    public static Projection project(RecurringTransaction item, List<RecurringCharge> chargesNewestFirst, LocalDate today) {
        if (chargesNewestFirst == null || chargesNewestFirst.isEmpty()) {
            return withoutCharges(item, today);
        }
        Frequency frequency = Frequency.fromCode(item.getFrequency());
        BigDecimal stored = item.getAmount();
        List<RecurringCharge> own;
        PriceChangeDto priceChange;
        if (isNewPriceOutsideBand(stored, chargesNewestFirst, frequency)) {
            own = chargesNewestFirst;
            priceChange = new PriceChangeDto(stored, chargesNewestFirst.get(0).amount(),
                    newPriceSince(chargesNewestFirst, frequency));
        } else {
            own = chargesNewestFirst.stream().filter(charge -> isInBand(stored, charge.amount())).toList();
            if (own.isEmpty()) {
                return withoutCharges(item, today);
            }
            priceChange = findPriceChange(stored, own);
        }
        RecurringCharge newest = own.get(0);
        LocalDate rolled = frequency.advance(newest.date());
        LocalDate storedDate = item.getNextDate();
        LocalDate next = storedDate != null && storedDate.isAfter(rolled) ? storedDate : rolled;
        return new Projection(newest.date(), newest.amount(), next, isOverdue(next, item, today), priceChange);
    }

    private static Projection withoutCharges(RecurringTransaction item, LocalDate today) {
        LocalDate stored = item.getNextDate();
        return new Projection(null, null, stored, isOverdue(stored, item, today), null);
    }

    private static boolean isInBand(BigDecimal storedAmount, BigDecimal amount) {
        if (storedAmount == null || amount == null) {
            return true;
        }
        BigDecimal halfWidth = storedAmount.abs().multiply(BAND_PERCENT).max(BAND_MINIMUM);
        return amount.subtract(storedAmount).abs().compareTo(halfWidth) <= 0;
    }

    private static boolean isNewPriceOutsideBand(BigDecimal storedAmount, List<RecurringCharge> chargesNewestFirst,
                                                  Frequency frequency) {
        if (storedAmount == null || chargesNewestFirst.size() < 2) {
            return false;
        }
        RecurringCharge newer = chargesNewestFirst.get(0);
        RecurringCharge older = chargesNewestFirst.get(1);
        return newer.amount() != null && older.amount() != null
                && !isInBand(storedAmount, newer.amount()) && !isInBand(storedAmount, older.amount())
                && agree(newer.amount(), older.amount())
                && isOneCadenceApart(older.date(), newer.date(), frequency);
    }

    private static boolean agree(BigDecimal a, BigDecimal b) {
        return a.subtract(b).abs().compareTo(PRICE_AGREEMENT) <= 0;
    }

    private static boolean isOneCadenceApart(LocalDate older, LocalDate newer, Frequency frequency) {
        long period = ChronoUnit.DAYS.between(older, frequency.advance(older));
        long gap = ChronoUnit.DAYS.between(older, newer);
        return Math.abs(gap - period) * CADENCE_TOLERANCE_DIVISOR <= period;
    }

    private static LocalDate newPriceSince(List<RecurringCharge> chargesNewestFirst, Frequency frequency) {
        BigDecimal price = chargesNewestFirst.get(0).amount();
        LocalDate since = chargesNewestFirst.get(0).date();
        for (int i = 1; i < chargesNewestFirst.size(); i++) {
            RecurringCharge charge = chargesNewestFirst.get(i);
            if (charge.amount() == null || !agree(price, charge.amount())
                    || !isOneCadenceApart(charge.date(), since, frequency)) {
                break;
            }
            since = charge.date();
        }
        return since;
    }

    private static boolean isOverdue(LocalDate expected, RecurringTransaction item, LocalDate today) {
        return expected != null && expected.plusDays(graceDays(Frequency.fromCode(item.getFrequency()))).isBefore(today);
    }

    private static int graceDays(Frequency frequency) {
        return switch (frequency) {
            case WEEKLY -> 2;
            case BI_WEEKLY -> 4;
            case MONTHLY -> 7;
            case QUARTERLY -> 10;
            case YEARLY -> 14;
        };
    }

    private static boolean sameAmount(BigDecimal a, BigDecimal b) {
        return a != null && b != null && a.compareTo(b) == 0;
    }

    private static PriceChangeDto findPriceChange(BigDecimal storedAmount, List<RecurringCharge> chargesNewestFirst) {
        BigDecimal newest = chargesNewestFirst.get(0).amount();
        if (storedAmount == null || newest == null || newest.compareTo(storedAmount) == 0) {
            return null;
        }
        if (chargesNewestFirst.size() < 2 || !sameAmount(newest, chargesNewestFirst.get(1).amount())) {
            return null;
        }
        LocalDate since = chargesNewestFirst.get(0).date();
        for (RecurringCharge charge : chargesNewestFirst) {
            if (charge.amount() == null || charge.amount().compareTo(newest) != 0) {
                break;
            }
            since = charge.date();
        }
        return new PriceChangeDto(storedAmount, newest, since);
    }
}
