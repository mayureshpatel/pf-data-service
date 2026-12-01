package com.mayureshpatel.pfdataservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

@DisplayName("MerchantNameSimilarity Unit Tests")
class MerchantNameSimilarityTest {

    @Test
    @DisplayName("should rank Kroger Fuel Center above Kroger for the fuel group, and the reverse for the plain group")
    void shouldRankKrogerLookAlikes() {
        String fuelGroup = "KROGER FUEL CTR";
        String plainGroup = "KROGER";

        double fuelToFuel = MerchantNameSimilarity.score(fuelGroup, "Kroger Fuel Center");
        double fuelToPlain = MerchantNameSimilarity.score(fuelGroup, "Kroger");
        double plainToPlain = MerchantNameSimilarity.score(plainGroup, "Kroger");
        double plainToFuel = MerchantNameSimilarity.score(plainGroup, "Kroger Fuel Center");

        assertThat(fuelToFuel).isCloseTo(2.75 / 3, within(1e-9));
        assertThat(fuelToPlain).isCloseTo(1.0 / 3, within(1e-9));
        assertThat(plainToPlain).isEqualTo(1.0);
        assertThat(plainToFuel).isCloseTo(1.0 / 3, within(1e-9));
    }

    @ParameterizedTest
    @CsvSource({
            "'WAL', 'Walmart', 0.9",
            "'AMZN MKTP US', 'Amazon', 0.25",
            "'NETFLIX.COM', 'Netflix', 0.5",
            "'SQ *BLUE BOTTLE', 'Blue Bottle Coffee', 0.5"
    })
    @DisplayName("should score prefixes and abbreviations below exact words")
    void shouldScorePartialWords(String group, String merchant, double expected) {

        double score = MerchantNameSimilarity.score(group, merchant);

        assertThat(score).isCloseTo(expected, within(1e-9));
    }

    @Test
    @DisplayName("should not count short words as prefixes or a merchant word twice")
    void shouldGuardShortAndReusedWords() {
        String group = "US US";

        double shortPrefix = MerchantNameSimilarity.score("A", "Apple");
        double reused = MerchantNameSimilarity.score(group, "US Bank");

        assertThat(shortPrefix).isZero();
        assertThat(reused).isCloseTo(1.0 / 3, within(1e-9));
    }

    @Test
    @DisplayName("should score zero for no word in common, blank or null names")
    void shouldScoreZero() {
        String group = "SHELL OIL";

        double unrelated = MerchantNameSimilarity.score(group, "Publix");
        double blank = MerchantNameSimilarity.score("  ", "Publix");
        double nullName = MerchantNameSimilarity.score(group, null);

        assertThat(unrelated).isZero();
        assertThat(blank).isZero();
        assertThat(nullName).isZero();
    }

    @Nested
    @DisplayName("Cases shared with pf-ui's merchant-helpers")
    class SharedCases {

        private static JsonNode cases(String section) {
            try (InputStream in = MerchantNameSimilarityTest.class.getResourceAsStream("/merchant-name-matching.json")) {
                return new ObjectMapper().readTree(in).get(section);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        private static Stream<JsonNode> each(String section) {
            return StreamSupport.stream(cases(section).spliterator(), false);
        }

        static Stream<Arguments> words() {
            return each("words").map(c -> Arguments.of(
                    c.get("name").asText(),
                    StreamSupport.stream(c.get("words").spliterator(), false).map(JsonNode::asText).toList()));
        }

        static Stream<Arguments> fits() {
            return each("fits").map(c -> Arguments.of(
                    c.get("first").asText(), c.get("second").asText(), c.get("fits").asBoolean()));
        }

        static Stream<Arguments> shares() {
            return each("shares").map(c -> Arguments.of(
                    c.get("group").asText(), c.get("merchant").asText(), c.get("shares").asBoolean()));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("words")
        @DisplayName("should split names into the same words as the client")
        void shouldSplitWords(String name, List<String> expected) {
            List<String> words = MerchantNameSimilarity.words(name);

            assertThat(words).containsExactlyElementsOf(expected);
        }

        @ParameterizedTest(name = "{0} / {1}")
        @MethodSource("fits")
        @DisplayName("should fit words the same way as the client")
        void shouldFitWords(String first, String second, boolean expected) {
            boolean fits = MerchantNameSimilarity.fits(first, second);

            assertThat(fits).isEqualTo(expected);
        }

        @ParameterizedTest(name = "{0} / {1}")
        @MethodSource("shares")
        @DisplayName("should find a shared name word the same way as the client")
        void shouldShareNameWords(String group, String merchant, boolean expected) {
            List<String> merchantWords = MerchantNameSimilarity.words(merchant);

            boolean shares = MerchantNameSimilarity.words(group).stream()
                    .anyMatch(word -> merchantWords.stream().anyMatch(own -> MerchantNameSimilarity.fits(word, own)));

            assertThat(shares).isEqualTo(expected);
        }
    }
}
