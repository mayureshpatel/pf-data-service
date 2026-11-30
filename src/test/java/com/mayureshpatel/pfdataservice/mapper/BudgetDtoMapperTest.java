package com.mayureshpatel.pfdataservice.mapper;

import com.mayureshpatel.pfdataservice.domain.budget.Budget;
import com.mayureshpatel.pfdataservice.domain.category.Category;
import com.mayureshpatel.pfdataservice.dto.budget.BudgetDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("BudgetDtoMapper Unit Tests")
class BudgetDtoMapperTest {

    @Test
    @DisplayName("Private constructor should be accessible for coverage")
    void testPrivateConstructor() throws Exception {
        Constructor<BudgetDtoMapper> constructor = BudgetDtoMapper.class.getDeclaredConstructor();
        constructor.setAccessible(true);

        BudgetDtoMapper instance = constructor.newInstance();

        assertNotNull(instance);
    }

    @Nested
    @DisplayName("Method: toDto")
    class ToDtoMappingTests {

        @Test
        @DisplayName("should return null when source is null")
        void toDto_shouldReturnNullWhenSourceIsNull() {
            BudgetDto result = BudgetDtoMapper.toDto(null);

            assertNull(result);
        }

        @Test
        @DisplayName("should map all fields when source is fully populated")
        void toDto_shouldMapAllFields() {
            Budget budget = Budget.builder()
                    .id(1L)
                    .userId(100L)
                    .category(Category.builder().id(50L).build())
                    .amount(new BigDecimal("1000.00"))
                    .month(10)
                    .year(2023)
                    .build();

            BudgetDto dto = BudgetDtoMapper.toDto(budget);

            assertNotNull(dto);
            assertEquals(budget.getId(), dto.id());
            assertEquals(budget.getUserId(), dto.userId());
            assertEquals(budget.getAmount(), dto.amount());
            assertEquals(budget.getMonth(), dto.month());
            assertEquals(budget.getYear(), dto.year());
            assertNotNull(dto.category());
            assertEquals(budget.getCategory().getId(), dto.category().id());
        }

        @Test
        @DisplayName("should handle null userId and categoryId")
        void toDto_shouldHandleNullIds() {
            Budget budget = Budget.builder()
                    .id(1L)
                    .userId(null)
                    .category(null)
                    .amount(new BigDecimal("1000.00"))
                    .month(10)
                    .year(2023)
                    .build();

            BudgetDto dto = BudgetDtoMapper.toDto(budget);

            assertNotNull(dto);
            assertNull(dto.userId());
            assertNull(dto.category());
        }
    }
}
