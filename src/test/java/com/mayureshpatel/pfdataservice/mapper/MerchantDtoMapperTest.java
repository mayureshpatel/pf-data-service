package com.mayureshpatel.pfdataservice.mapper;

import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("MerchantDtoMapper Unit Tests")
class MerchantDtoMapperTest {

    @Test
    @DisplayName("Private constructor should be accessible for coverage")
    void testPrivateConstructor() throws Exception {
        Constructor<MerchantDtoMapper> constructor = MerchantDtoMapper.class.getDeclaredConstructor();
        constructor.setAccessible(true);

        MerchantDtoMapper instance = constructor.newInstance();

        assertNotNull(instance);
    }

    @Nested
    @DisplayName("Method: toDto")
    class ToDtoMappingTests {

        @Test
        @DisplayName("should return null when source is null")
        void toDto_shouldReturnNullWhenSourceIsNull() {
            MerchantDto result = MerchantDtoMapper.toDto(null);

            assertNull(result);
        }

        @Test
        @DisplayName("should map all fields when source is fully populated")
        void toDto_shouldMapAllFields() {
            Merchant merchant = Merchant.builder()
                    .id(1L)
                    .userId(100L)
                    .name("McDonald's")
                    .city("Atlanta")
                    .state("GA")
                    .postalCode("30301")
                    .country("USA")
                    .linkCount(4)
                    .build();

            MerchantDto dto = MerchantDtoMapper.toDto(merchant);

            assertNotNull(dto);
            assertEquals(merchant.getId(), dto.id());
            assertEquals(merchant.getUserId(), dto.userId());
            assertEquals(merchant.getName(), dto.name());
            assertEquals(merchant.getCity(), dto.city());
            assertEquals(merchant.getState(), dto.state());
            assertEquals(merchant.getPostalCode(), dto.postalCode());
            assertEquals(merchant.getCountry(), dto.country());
            assertEquals(4, dto.linkCount());
        }

        @Test
        @DisplayName("should handle unset location fields")
        void toDto_shouldHandleUnsetLocationFields() {
            Merchant merchant = Merchant.builder()
                    .id(1L)
                    .userId(100L)
                    .name("Test")
                    .build();

            MerchantDto dto = MerchantDtoMapper.toDto(merchant);

            assertNotNull(dto);
            assertNull(dto.city());
            assertNull(dto.state());
            assertNull(dto.postalCode());
            assertNull(dto.country());
            assertEquals(0, dto.linkCount());
        }
    }
}
