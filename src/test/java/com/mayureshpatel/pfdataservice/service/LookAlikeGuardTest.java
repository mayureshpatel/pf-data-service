package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.dto.merchant.LookAlikeWarningDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("LookAlikeGuard Unit Tests")
class LookAlikeGuardTest {

    private static final Merchant KROGER = Merchant.builder().id(1L).name("Kroger").build();
    private static final Merchant FUEL_CENTER = Merchant.builder().id(2L).name("Kroger Fuel Center").build();
    private static final Merchant WALMART = Merchant.builder().id(3L).name("Walmart").build();
    private static final Merchant AMAZON = Merchant.builder().id(4L).name("Amazon").build();
    private static final String KROGER_WORD = "KROGER";
    private static final String STORE_431 = "KROGER #431 DAYTON OH";
    private static final String FUEL_1 = "KROGER FUEL CTR #1 DAYTON OH";

    @Test
    @DisplayName("should flag fuel descriptions linked to Kroger, naming Kroger Fuel Center and the plain group")
    void shouldFlagFuelDescriptionsForKroger() {
        List<String> descriptions = List.of(
                STORE_431,
                FUEL_1,
                "KROGER #122 CENTERVILLE OH",
                "KROGER FUEL CTR #2 KETTERING OH");

        List<LookAlikeWarningDto> warnings = LookAlikeGuard.check(KROGER, List.of(KROGER, FUEL_CENTER, WALMART), descriptions);

        assertThat(warnings).hasSize(1);
        LookAlikeWarningDto warning = warnings.get(0);
        assertThat(warning.groupName()).isEqualTo("KROGER FUEL CTR");
        assertThat(warning.words()).containsExactly("FUEL", "CTR");
        assertThat(warning.descriptions()).containsExactly(FUEL_1, "KROGER FUEL CTR #2 KETTERING OH");
        assertThat(warning.merchants()).extracting(MerchantDto::name).containsExactly("Kroger Fuel Center");
        assertThat(warning.nextToGroup()).isEqualTo(KROGER_WORD);
    }

    @Test
    @DisplayName("should not warn when every description fits the merchant, even with a look-alike merchant around")
    void shouldNotWarnWhenDescriptionsFit() {
        List<String> descriptions = List.of(STORE_431, "KROGER #122 CENTERVILLE OH");

        List<LookAlikeWarningDto> toKroger = LookAlikeGuard.check(KROGER, List.of(KROGER, FUEL_CENTER), descriptions);
        List<LookAlikeWarningDto> fuelToFuel = LookAlikeGuard.check(
                FUEL_CENTER, List.of(KROGER, FUEL_CENTER), List.of(FUEL_1));

        assertThat(toKroger).isEmpty();
        assertThat(fuelToFuel).isEmpty();
    }

    @Test
    @DisplayName("should not warn about extra words that no merchant or selected group claims")
    void shouldNotWarnAboutUnclaimedWords() {
        Merchant payments = Merchant.builder().id(5L).name("Payments Co").build();

        List<LookAlikeWarningDto> marketplace = LookAlikeGuard.check(
                KROGER, List.of(KROGER, WALMART), List.of("KROGER MARKETPLACE #12 DAYTON OH"));
        List<LookAlikeWarningDto> weakerRival = LookAlikeGuard.check(
                AMAZON, List.of(AMAZON, payments), List.of("AMAZON MKTPLACE PMTS"));

        assertThat(marketplace).isEmpty();
        assertThat(weakerRival).isEmpty();
    }

    @Test
    @DisplayName("should flag a look-alike group in the selection even when no other merchant exists yet")
    void shouldFlagLookAlikeGroupWithoutRival() {
        List<String> descriptions = List.of(STORE_431, FUEL_1);

        List<LookAlikeWarningDto> warnings = LookAlikeGuard.check(KROGER, List.of(KROGER), descriptions);
        List<LookAlikeWarningDto> fuelAlone = LookAlikeGuard.check(KROGER, List.of(KROGER), List.of(FUEL_1));

        assertThat(warnings).singleElement().satisfies(warning -> {
            assertThat(warning.words()).containsExactly("FUEL", "CTR");
            assertThat(warning.merchants()).isEmpty();
            assertThat(warning.nextToGroup()).isEqualTo(KROGER_WORD);
        });
        assertThat(fuelAlone).isEmpty();
    }

    @Test
    @DisplayName("should warn when the descriptions lack words of the merchant's name and another merchant fits them better")
    void shouldWarnAboutMissingWordsWhenRivalFitsBetter() {
        List<String> descriptions = List.of(STORE_431);

        List<LookAlikeWarningDto> warnings = LookAlikeGuard.check(FUEL_CENTER, List.of(KROGER, FUEL_CENTER), descriptions);

        assertThat(warnings).singleElement().satisfies(warning -> {
            assertThat(warning.groupName()).isEqualTo(KROGER_WORD);
            assertThat(warning.words()).isEmpty();
            assertThat(warning.missingWords()).containsExactly("FUEL", "CENTER");
            assertThat(warning.merchants()).extracting(MerchantDto::name).containsExactly("Kroger");
            assertThat(warning.nextToGroup()).isNull();
        });
    }

    @Test
    @DisplayName("should not warn about words only the merchant has when no other merchant fits better")
    void shouldNotWarnAboutMissingWordsWithoutRival() {
        Merchant prime = Merchant.builder().id(7L).name("Amazon Prime Video").build();

        List<LookAlikeWarningDto> alone = LookAlikeGuard.check(FUEL_CENTER, List.of(FUEL_CENTER, WALMART), List.of(STORE_431));
        List<LookAlikeWarningDto> shortForm = LookAlikeGuard.check(
                prime, List.of(prime, KROGER), List.of("AMAZON PRIME*2K4 AMZN.COM/BILL"));
        List<LookAlikeWarningDto> withFitting = LookAlikeGuard.check(
                prime, List.of(prime, AMAZON), List.of("PRIME VIDEO*AB12"));

        assertThat(alone).isEmpty();
        assertThat(shortForm).isEmpty();
        assertThat(withFitting).isEmpty();
    }

    @Test
    @DisplayName("should list warnings with the most descriptions first")
    void shouldOrderWarningsByDescriptionCount() {
        Merchant pharmacy = Merchant.builder().id(6L).name("Kroger Pharmacy").build();
        List<String> descriptions = List.of(
                "KROGER PHARMACY #9",
                "KROGER FUEL CTR #1",
                "KROGER FUEL CTR #2");

        List<LookAlikeWarningDto> warnings = LookAlikeGuard.check(KROGER, List.of(KROGER, FUEL_CENTER, pharmacy), descriptions);

        assertThat(warnings).extracting(LookAlikeWarningDto::groupName).containsExactly("KROGER FUEL CTR", "KROGER PHARMACY");
        assertThat(warnings.get(1).merchants()).extracting(MerchantDto::name).containsExactly("Kroger Pharmacy");
        assertThat(warnings.get(1).nextToGroup()).isNull();
    }

    @Test
    @DisplayName("should not treat a short word or one that keeps vowels as an abbreviation of a rival's word")
    void shouldNotTreatLooseAbbreviationsAsRivals() {
        Merchant lawncare = Merchant.builder().id(10L).name("Gibson Lawncare").build();
        Merchant cheesecake = Merchant.builder().id(11L).name("Cheesecake Factory").build();
        Merchant delta = Merchant.builder().id(12L).name("Delta Airlines").build();
        Merchant chipotle = Merchant.builder().id(13L).name("Chipotle").build();

        List<LookAlikeWarningDto> check = LookAlikeGuard.check(
                lawncare, List.of(lawncare, cheesecake), List.of("Check (Inclearing)"));
        List<LookAlikeWarningDto> flight = LookAlikeGuard.check(delta, List.of(delta, chipotle), List.of("COT*FLT"));
        List<LookAlikeWarningDto> shortForm = LookAlikeGuard.check(
                WALMART, List.of(WALMART, AMAZON), List.of("AMZN MKTP US*2K4"));

        assertThat(check).isEmpty();
        assertThat(flight).isEmpty();
        assertThat(shortForm).singleElement().satisfies(warning -> {
            assertThat(warning.words()).containsExactly("AMZN");
            assertThat(warning.merchants()).extracting(MerchantDto::name).containsExactly("Amazon");
        });
    }

    @Test
    @DisplayName("should not treat a rival's word as fitting when it is only the start of a longer or a short description word")
    void shouldNotTreatWordStartsAsRivals() {
        Merchant state = Merchant.builder().id(20L).name("United States Department of State").build();
        Merchant boarding = Merchant.builder().id(21L).name("Boarding Pass Coffee").build();
        Merchant parking = Merchant.builder().id(22L).name("Peak Parking").build();
        Merchant columbia = Merchant.builder().id(23L).name("Columbia").build();

        List<LookAlikeWarningDto> passport = LookAlikeGuard.check(
                state, List.of(state, boarding), List.of("ONLINE PASSPORT FEES"));
        List<LookAlikeWarningDto> dotCom = LookAlikeGuard.check(
                parking, List.of(parking, columbia), List.of("PEAKPARKING.COM"));

        assertThat(passport).isEmpty();
        assertThat(dotCom).isEmpty();
    }

    @Test
    @DisplayName("should ignore filler words and words that follow the first word in three or more merchant names")
    void shouldIgnoreFillerAndCommonWords() {
        Merchant refund = Merchant.builder().id(30L).name("Georgia State Tax Refund").build();
        Merchant drivers = Merchant.builder().id(31L).name("Georgia Department of Driver Services").build();
        Merchant vehicles = Merchant.builder().id(32L).name("Georgia Department of Motor Vehicles").build();
        Merchant resources = Merchant.builder().id(33L).name("Georgia Department of Natural Resources").build();
        Merchant pie = Merchant.builder().id(34L).name("2 Guys and a Pie").build();
        Merchant spice = Merchant.builder().id(35L).name("Slice and Spice").build();
        List<Merchant> merchants = List.of(refund, drivers, vehicles, resources);

        List<LookAlikeWarningDto> revenue = LookAlikeGuard.check(refund, merchants, List.of("GA Department of Revenue"));
        List<LookAlikeWarningDto> pizzeria = LookAlikeGuard.check(
                pie, List.of(pie, spice), List.of("SLICE*GUYSAPIEPIZZERIA"));
        List<LookAlikeWarningDto> family = LookAlikeGuard.check(
                WALMART, List.of(WALMART, KROGER, FUEL_CENTER, Merchant.builder().id(36L).name("Kroger Pharmacy").build()),
                List.of(STORE_431));

        assertThat(revenue).isEmpty();
        assertThat(pizzeria).singleElement().satisfies(warning -> {
            assertThat(warning.words()).containsExactly("SLICE");
            assertThat(warning.missingWords()).containsExactly("PIE");
        });
        assertThat(family).singleElement().satisfies(warning ->
                assertThat(warning.words()).containsExactly(KROGER_WORD));
    }

    @Test
    @DisplayName("should ignore a first word shared by three or more merchant names when no merchant has it as its whole name")
    void shouldIgnorePlaceWords() {
        Merchant amorino = Merchant.builder().id(40L).name("Amorino").build();
        Merchant provisions = Merchant.builder().id(41L).name("Roswell Provisions").build();
        Merchant cityWalk = Merchant.builder().id(42L).name("Roswell City Walk").build();
        Merchant miniMart = Merchant.builder().id(43L).name("Roswell Mini Mart").build();

        List<LookAlikeWarningDto> gelato = LookAlikeGuard.check(
                amorino, List.of(amorino, provisions, cityWalk, miniMart), List.of("PP*ROSWELL GELATO LLC COLLEYVILLE"));

        assertThat(gelato).isEmpty();
    }

    @Test
    @DisplayName("should ignore a cut-off word that starts an ignored common word")
    void shouldIgnoreCutOffCommonWords() {
        Merchant refund = Merchant.builder().id(50L).name("Georgia State Tax Refund").build();
        Merchant drivers = Merchant.builder().id(51L).name("Georgia Department of Driver Services").build();
        Merchant vehicles = Merchant.builder().id(52L).name("Georgia Department of Motor Vehicles").build();
        Merchant resources = Merchant.builder().id(53L).name("Georgia Department of Natural Resources").build();

        List<LookAlikeWarningDto> cutOff = LookAlikeGuard.check(
                refund, List.of(refund, drivers, vehicles, resources), List.of("Georgia Departme"));

        assertThat(cutOff).isEmpty();
    }
}
