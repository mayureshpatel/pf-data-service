package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.transaction.RecurringCharge;
import com.mayureshpatel.pfdataservice.domain.transaction.RecurringTransaction;
import com.mayureshpatel.pfdataservice.service.RecurringProjection.Projection;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("RecurringProjection Unit Tests")
class RecurringProjectionTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 24);
    private static final String STORED_AMOUNT = "10.00";
    private static final String NEW_AMOUNT = "12.00";
    private static final String MONTHLY = "MONTHLY";
    private static final String WEEKLY = "WEEKLY";
    private static final String YEARLY = "YEARLY";
    private static final String UNRELATED = "54.99";
    private static final String MID_AMOUNT = "11.00";
    private static final String HIGH_AMOUNT = "15.00";

    private static RecurringTransaction item(String frequency, LocalDate nextDate) {
        return RecurringTransaction.builder()
                .frequency(frequency)
                .nextDate(nextDate)
                .amount(new BigDecimal(STORED_AMOUNT))
                .build();
    }

    private static RecurringCharge charge(LocalDate date, String amount) {
        return new RecurringCharge(date, new BigDecimal(amount));
    }

    @Nested
    @DisplayName("without matched charges")
    class WithoutChargesTests {

        @Test
        @DisplayName("should use the stored next date when nothing matched")
        void shouldUseStoredNextDate() {
            Projection result = RecurringProjection.project(item(MONTHLY, TODAY.plusDays(5)), List.of(), TODAY);

            assertEquals(TODAY.plusDays(5), result.projectedNextDate());
            assertFalse(result.overdue());
            assertNull(result.lastChargeDate());
            assertNull(result.lastChargeAmount());
            assertNull(result.priceChange());
        }

        @Test
        @DisplayName("should flag a stored next date well in the past as overdue")
        void shouldFlagPastStoredDate() {
            Projection result = RecurringProjection.project(item(MONTHLY, TODAY.minusDays(10)), List.of(), TODAY);

            assertTrue(result.overdue());
            assertEquals(TODAY.minusDays(10), result.projectedNextDate());
        }

        @Test
        @DisplayName("should give a late statement a grace period before flagging it overdue")
        void shouldGiveGracePeriod() {
            Projection justLate = RecurringProjection.project(item(MONTHLY, TODAY.minusDays(7)), List.of(), TODAY);
            Projection weeklyLate = RecurringProjection.project(item(WEEKLY, TODAY.minusDays(3)), List.of(), TODAY);

            assertFalse(justLate.overdue());
            assertTrue(weeklyLate.overdue());
        }
    }

    @Nested
    @DisplayName("rolling forward from the last charge")
    class RollForwardTests {

        private final LocalDate last = TODAY.minusDays(2);

        private LocalDate rolled(String frequency) {
            return RecurringProjection.project(item(frequency, TODAY.minusYears(1)), List.of(charge(last, STORED_AMOUNT)), TODAY)
                    .projectedNextDate();
        }

        @Test
        @DisplayName("should roll forward by each frequency")
        void shouldRollByFrequency() {
            assertEquals(last.plusWeeks(1), rolled(WEEKLY));
            assertEquals(last.plusWeeks(2), rolled("BI_WEEKLY"));
            assertEquals(last.plusMonths(1), rolled(MONTHLY));
            assertEquals(last.plusMonths(3), rolled("QUARTERLY"));
            assertEquals(last.plusYears(1), rolled(YEARLY));
        }

        @Test
        @DisplayName("should report the last charge date and amount")
        void shouldReportLastCharge() {
            Projection result = RecurringProjection.project(item(MONTHLY, TODAY), List.of(charge(last, STORED_AMOUNT)), TODAY);

            assertEquals(last, result.lastChargeDate());
            assertEquals(0, new BigDecimal(STORED_AMOUNT).compareTo(result.lastChargeAmount()));
            assertFalse(result.overdue());
        }

        @Test
        @DisplayName("should keep a stored next date that is later than the rolled one: the user pushed it out")
        void shouldKeepALaterStoredDate() {
            Projection result = RecurringProjection.project(
                    item(MONTHLY, TODAY.plusDays(40)), List.of(charge(last, STORED_AMOUNT)), TODAY);

            assertEquals(TODAY.plusDays(40), result.projectedNextDate());
            assertFalse(result.overdue());
        }

        @Test
        @DisplayName("should prefer the rolled date over a stored one the real charges have overtaken")
        void shouldPreferRolledOverStaleStoredDate() {
            Projection result = RecurringProjection.project(
                    item(MONTHLY, TODAY.minusYears(1)), List.of(charge(last, STORED_AMOUNT)), TODAY);

            assertEquals(last.plusMonths(1), result.projectedNextDate());
        }

        @Test
        @DisplayName("should flag a rolled date in the past as overdue")
        void shouldFlagOverdueAfterRolling() {
            Projection result = RecurringProjection.project(
                    item(MONTHLY, TODAY.minusMonths(3)), List.of(charge(TODAY.minusMonths(1).minusDays(12), STORED_AMOUNT)), TODAY);

            assertTrue(result.overdue());
            assertEquals(TODAY.minusDays(12), result.projectedNextDate());
        }
    }

    @Nested
    @DisplayName("price change")
    class PriceChangeTests {

        @Test
        @DisplayName("should report no price change when the newest charge equals the stored amount")
        void shouldReportNoChangeWhenEqual() {
            Projection result = RecurringProjection.project(
                    item(MONTHLY, TODAY), List.of(charge(TODAY.minusDays(1), "10.0")), TODAY);

            assertNull(result.priceChange());
        }

        @Test
        @DisplayName("should report the price change with the first date at the new amount")
        void shouldReportChangeWithSince() {
            List<RecurringCharge> charges = List.of(
                    charge(TODAY.minusDays(2), NEW_AMOUNT),
                    charge(TODAY.minusDays(32), NEW_AMOUNT),
                    charge(TODAY.minusDays(62), "10.00"));

            Projection result = RecurringProjection.project(item(MONTHLY, TODAY), charges, TODAY);

            assertNotNull(result.priceChange());
            assertEquals(0, new BigDecimal(STORED_AMOUNT).compareTo(result.priceChange().previousAmount()));
            assertEquals(0, new BigDecimal(NEW_AMOUNT).compareTo(result.priceChange().newAmount()));
            assertEquals(TODAY.minusDays(32), result.priceChange().since());
        }

        @Test
        @DisplayName("should find the start of the run when the price changed twice")
        void shouldFindRunStartAfterTwoChanges() {
            List<RecurringCharge> charges = List.of(
                    charge(TODAY.minusDays(2), NEW_AMOUNT),
                    charge(TODAY.minusDays(32), NEW_AMOUNT),
                    charge(TODAY.minusDays(62), MID_AMOUNT),
                    charge(TODAY.minusDays(92), "10.00"));

            Projection result = RecurringProjection.project(item(MONTHLY, TODAY), charges, TODAY);

            assertEquals(TODAY.minusDays(32), result.priceChange().since());
            assertEquals(0, new BigDecimal(NEW_AMOUNT).compareTo(result.priceChange().newAmount()));
        }

        @Test
        @DisplayName("should not report a price change from one charge at a new price")
        void shouldWaitForASecondChargeAtTheNewPrice() {
            List<RecurringCharge> charges = List.of(
                    charge(TODAY.minusDays(2), NEW_AMOUNT),
                    charge(TODAY.minusDays(32), STORED_AMOUNT));

            assertNull(RecurringProjection.project(item(MONTHLY, TODAY), charges, TODAY).priceChange());
        }

        @Test
        @DisplayName("should not report a price change for a bill that varies every month")
        void shouldIgnoreVariableBills() {
            List<RecurringCharge> charges = List.of(
                    charge(TODAY.minusDays(2), "91.40"),
                    charge(TODAY.minusDays(32), "87.12"),
                    charge(TODAY.minusDays(62), "90.00"));

            assertNull(RecurringProjection.project(item(MONTHLY, TODAY), charges, TODAY).priceChange());
        }
    }

    @Nested
    @DisplayName("unrelated purchases at the same merchant")
    class UnrelatedPurchaseTests {

        private final LocalDate lastMonthly = TODAY.minusDays(12);

        private Projection project(String frequency, List<RecurringCharge> charges) {
            return RecurringProjection.project(item(frequency, TODAY.minusYears(1)), charges, TODAY);
        }

        @Test
        @DisplayName("should take the monthly charge as the last charge among several unrelated purchases")
        void shouldIgnoreUnrelatedPurchasesBesideTheMonthlyCharge() {
            List<RecurringCharge> charges = List.of(
                    charge(TODAY.minusDays(3), UNRELATED),
                    charge(TODAY.minusDays(8), "23.10"),
                    charge(lastMonthly, STORED_AMOUNT),
                    charge(TODAY.minusDays(20), "140.00"));

            Projection result = project(MONTHLY, charges);

            assertEquals(lastMonthly, result.lastChargeDate());
            assertEquals(0, new BigDecimal(STORED_AMOUNT).compareTo(result.lastChargeAmount()));
            assertEquals(lastMonthly.plusMonths(1), result.projectedNextDate());
            assertNull(result.priceChange());
        }

        @Test
        @DisplayName("should ignore an unrelated purchase newer than the real charge")
        void shouldIgnoreANewerUnrelatedPurchase() {
            List<RecurringCharge> charges = List.of(
                    charge(TODAY.minusDays(1), "89.99"),
                    charge(lastMonthly, STORED_AMOUNT),
                    charge(lastMonthly.minusMonths(1), STORED_AMOUNT));

            Projection result = project(MONTHLY, charges);

            assertEquals(lastMonthly, result.lastChargeDate());
            assertEquals(lastMonthly.plusMonths(1), result.projectedNextDate());
            assertNull(result.priceChange());
        }

        @Test
        @DisplayName("should give no last charge when no charge is within the band")
        void shouldGiveNoLastChargeWhenNothingIsInBand() {
            LocalDate stored = TODAY.plusDays(4);

            Projection result = RecurringProjection.project(item(MONTHLY, stored),
                    List.of(charge(TODAY.minusDays(3), UNRELATED), charge(TODAY.minusDays(9), "23.10")), TODAY);

            assertNull(result.lastChargeDate());
            assertNull(result.lastChargeAmount());
            assertNull(result.priceChange());
            assertEquals(stored, result.projectedNextDate());
        }

        @Test
        @DisplayName("should count a charge exactly on the band edge and use the one dollar floor for a small amount")
        void shouldKeepTheBandEdgesInclusive() {
            RecurringTransaction small = RecurringTransaction.builder()
                    .frequency(MONTHLY).nextDate(TODAY).amount(new BigDecimal("3.00")).build();

            Projection edge = project(MONTHLY, List.of(charge(lastMonthly, "12.00")));
            Projection floor = RecurringProjection.project(small, List.of(charge(lastMonthly, "4.00")), TODAY);
            Projection outside = RecurringProjection.project(small, List.of(charge(lastMonthly, "4.01")), TODAY);

            assertEquals(lastMonthly, edge.lastChargeDate());
            assertEquals(lastMonthly, floor.lastChargeDate());
            assertNull(outside.lastChargeDate());
        }

        @Test
        @DisplayName("should detect a real price change beside unrelated purchases and follow it")
        void shouldDetectAPriceChangeNextToUnrelatedPurchases() {
            LocalDate newest = TODAY.minusDays(5);
            List<RecurringCharge> charges = List.of(
                    charge(newest, HIGH_AMOUNT),
                    charge(newest.minusMonths(1), HIGH_AMOUNT),
                    charge(newest.minusMonths(1).minusDays(4), UNRELATED),
                    charge(newest.minusMonths(2), STORED_AMOUNT));

            Projection result = project(MONTHLY, charges);

            assertEquals(newest, result.lastChargeDate());
            assertEquals(0, new BigDecimal(HIGH_AMOUNT).compareTo(result.lastChargeAmount()));
            assertEquals(newest.plusMonths(1), result.projectedNextDate());
            assertNotNull(result.priceChange());
            assertEquals(0, new BigDecimal(STORED_AMOUNT).compareTo(result.priceChange().previousAmount()));
            assertEquals(0, new BigDecimal(HIGH_AMOUNT).compareTo(result.priceChange().newAmount()));
            assertEquals(newest.minusMonths(1), result.priceChange().since());
        }

        @Test
        @DisplayName("should not treat one large out-of-band purchase as a price change")
        void shouldNotTreatASingleLargePurchaseAsAPriceChange() {
            List<RecurringCharge> charges = List.of(
                    charge(TODAY.minusDays(2), "250.00"),
                    charge(lastMonthly, STORED_AMOUNT));

            Projection result = project(MONTHLY, charges);

            assertNull(result.priceChange());
            assertEquals(lastMonthly, result.lastChargeDate());
        }

        @Test
        @DisplayName("should not treat two out-of-band charges that disagree on amount as a price change")
        void shouldNotTreatDisagreeingChargesAsAPriceChange() {
            List<RecurringCharge> charges = List.of(
                    charge(TODAY.minusDays(2), HIGH_AMOUNT),
                    charge(TODAY.minusDays(32), "16.50"),
                    charge(TODAY.minusDays(62), STORED_AMOUNT));

            Projection result = project(MONTHLY, charges);

            assertNull(result.priceChange());
            assertEquals(TODAY.minusDays(62), result.lastChargeDate());
        }

        @Test
        @DisplayName("should not treat two agreeing out-of-band charges that are not one cadence apart as a price change")
        void shouldNotTreatSameDayPurchasesAsAPriceChange() {
            List<RecurringCharge> charges = List.of(
                    charge(TODAY.minusDays(2), HIGH_AMOUNT),
                    charge(TODAY.minusDays(4), HIGH_AMOUNT),
                    charge(lastMonthly, STORED_AMOUNT));

            Projection result = project(MONTHLY, charges);

            assertNull(result.priceChange());
            assertEquals(lastMonthly, result.lastChargeDate());
        }

        @Test
        @DisplayName("should still detect a small price change between in-band charges")
        void shouldKeepDetectingAPriceChangeInsideTheBand() {
            List<RecurringCharge> charges = List.of(
                    charge(TODAY.minusDays(40), UNRELATED),
                    charge(TODAY.minusDays(2), MID_AMOUNT),
                    charge(TODAY.minusDays(32), MID_AMOUNT),
                    charge(TODAY.minusDays(62), STORED_AMOUNT));

            Projection result = project(MONTHLY, charges);

            assertEquals(TODAY.minusDays(2), result.lastChargeDate());
            assertNotNull(result.priceChange());
            assertEquals(0, new BigDecimal(MID_AMOUNT).compareTo(result.priceChange().newAmount()));
            assertEquals(TODAY.minusDays(32), result.priceChange().since());
        }

        @Test
        @DisplayName("should use a yearly period for the price change cadence")
        void shouldUseTheYearlyPeriod() {
            LocalDate newest = TODAY.minusDays(30);
            List<RecurringCharge> yearly = List.of(charge(newest, HIGH_AMOUNT), charge(newest.minusYears(1).plusDays(20), HIGH_AMOUNT));
            List<RecurringCharge> monthlyApart = List.of(charge(newest, HIGH_AMOUNT), charge(newest.minusMonths(1), HIGH_AMOUNT));

            Projection agreed = project(YEARLY, yearly);
            Projection tooClose = project(YEARLY, monthlyApart);

            assertNotNull(agreed.priceChange());
            assertEquals(newest.plusYears(1), agreed.projectedNextDate());
            assertNull(tooClose.priceChange());
        }

        @Test
        @DisplayName("should use a weekly period for the price change cadence")
        void shouldUseTheWeeklyPeriod() {
            LocalDate newest = TODAY.minusDays(3);
            List<RecurringCharge> inside = List.of(charge(newest, HIGH_AMOUNT), charge(newest.minusDays(8), HIGH_AMOUNT));
            List<RecurringCharge> outside = List.of(charge(newest, HIGH_AMOUNT), charge(newest.minusDays(9), HIGH_AMOUNT));

            Projection near = project(WEEKLY, inside);
            Projection far = project(WEEKLY, outside);

            assertNotNull(near.priceChange());
            assertEquals(newest.plusWeeks(1), near.projectedNextDate());
            assertNull(far.priceChange());
        }
    }
}
