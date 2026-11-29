package com.mayureshpatel.pfdataservice.dto.merchant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Verifies {@code MerchantDto}'s record accessors map their constructor arguments 1:1. */
@DisplayName("MerchantDto Structure Tests")
class MerchantDtoTest {

    @Test
    @DisplayName("should correctly map all fields")
    void shouldPopulateFields() {
        MerchantDto dto = new MerchantDto(1L, 2L, "Starbucks", "Atlanta", "GA", "30301", "USA", 3, 2, 17, List.of("Starbucks Reserve"));

        assertEquals(1L, dto.id());
        assertEquals(2L, dto.userId());
        assertEquals("Starbucks", dto.name());
        assertEquals("Atlanta", dto.city());
        assertEquals("GA", dto.state());
        assertEquals("30301", dto.postalCode());
        assertEquals("USA", dto.country());
        assertEquals(3, dto.linkCount());
        assertEquals(2, dto.ruleCount());
        assertEquals(17, dto.transactionCount());
        assertEquals(List.of("Starbucks Reserve"), dto.similarNames());
    }

    @Test
    @DisplayName("PF-986: should read an absent similar-names list as empty")
    void shouldDefaultSimilarNamesToEmpty() {
        // act
        MerchantDto dto = MerchantDto.builder().id(1L).name("Starbucks").build();

        // assert & verify
        assertEquals(List.of(), dto.similarNames());
    }
}
