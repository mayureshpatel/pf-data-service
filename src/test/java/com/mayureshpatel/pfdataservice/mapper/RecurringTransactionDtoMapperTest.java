package com.mayureshpatel.pfdataservice.mapper;

import com.mayureshpatel.pfdataservice.domain.transaction.RecurringTransaction;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.RecurringTransactionDto;
import com.mayureshpatel.pfdataservice.service.RecurringProjection;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("RecurringTransactionDtoMapper Unit Tests")
class RecurringTransactionDtoMapperTest {

    @Test
    @DisplayName("Private constructor should be accessible for coverage")
    void testPrivateConstructor() throws Exception {
        Constructor<RecurringTransactionDtoMapper> constructor = RecurringTransactionDtoMapper.class.getDeclaredConstructor();
        constructor.setAccessible(true);

        RecurringTransactionDtoMapper instance = constructor.newInstance();

        assertNotNull(instance);
    }

    @Nested
    @DisplayName("Method: toDto")
    class ToDtoMappingTests {

        private static final RecurringProjection.Projection NO_PROJECTION = new RecurringProjection.Projection(null, null, null, false, null);

        private static RecurringProjection.Projection projectionFor(RecurringTransaction rt) {
            return new RecurringProjection.Projection(null, null, rt.getNextDate(), false, null);
        }

        @Test
        @DisplayName("should return null when source is null")
        void toDto_shouldReturnNullWhenSourceIsNull() {
            RecurringTransactionDto result = RecurringTransactionDtoMapper.toDto(null, NO_PROJECTION);

            assertNull(result);
        }

        @Test
        @DisplayName("should map all fields when source is fully populated")
        void toDto_shouldMapAllFields() {
            LocalDate nextDate = LocalDate.now().plusDays(30);
            RecurringTransaction rt = RecurringTransaction.builder()
                    .id(1L)
                    .userId(100L)
                    .amount(new BigDecimal("15.99"))
                    .frequency("MONTHLY")
                    .nextDate(nextDate)
                    .active(true)
                    .build();

            RecurringTransactionDto dto = RecurringTransactionDtoMapper.toDto(rt, projectionFor(rt));

            assertNotNull(dto);
            assertEquals(rt.getId(), dto.id());
            assertEquals(rt.getUserId(), dto.userId());
            assertEquals(rt.getAmount(), dto.amount());
            assertEquals("MONTHLY", dto.frequency().name());
            assertEquals(rt.getNextDate(), dto.nextDate());
            assertTrue(dto.active());
        }

        @Test
        @DisplayName("should handle null userId")
        void toDto_shouldHandleNullUserId() {
            RecurringTransaction rt = RecurringTransaction.builder()
                    .id(1L)
                    .userId(null)
                    .frequency("WEEKLY")
                    .build();

            RecurringTransactionDto dto = RecurringTransactionDtoMapper.toDto(rt, projectionFor(rt));

            assertNotNull(dto);
            assertNull(dto.userId());
        }
    }
}
