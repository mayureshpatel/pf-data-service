package com.mayureshpatel.pfdataservice.repository.account;

import com.mayureshpatel.pfdataservice.domain.account.AccountType;
import com.mayureshpatel.pfdataservice.dto.account.AccountTypeCreateRequest;
import com.mayureshpatel.pfdataservice.repository.BaseRepositoryTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@Import(AccountTypeRepository.class)
@DisplayName("AccountTypeRepository Integration Tests (PostgreSQL)")
class AccountTypeRepositoryTest extends BaseRepositoryTest {

    @Autowired
    private AccountTypeRepository repository;

    @Nested
    @DisplayName("CRUD Operations")
    class CrudTests {
        @Test
        @DisplayName("should insert and find active account types ordered by sort order")
        void shouldInsertAndFind() {
            repository.insert(AccountTypeCreateRequest.builder()
                    .code("TST1")
                    .label("Test 1")
                    .icon("icon1")
                    .color("#111")
                    .isAsset(true)
                    .sortOrder(10)
                    .isActive(true)
                    .build());

            repository.insert(AccountTypeCreateRequest.builder()
                    .code("TST2")
                    .label("Test 2")
                    .icon("icon2")
                    .color("#222")
                    .isAsset(false)
                    .sortOrder(5)
                    .isActive(true)
                    .build());

            List<AccountType> result = repository.findByIsActiveTrueOrderBySortOrder();

            assertTrue(result.size() >= 2);
            assertTrue(result.indexOf(result.stream().filter(a -> "TST2".equals(a.getCode())).findFirst().get()) <
                       result.indexOf(result.stream().filter(a -> "TST1".equals(a.getCode())).findFirst().get()));
        }

        @Test
        @DisplayName("should delete by code")
        void shouldDeleteByCode() {
            repository.insert(AccountTypeCreateRequest.builder()
                    .code("DEL1")
                    .label("Delete Me")
                    .sortOrder(1)
                    .isActive(true)
                    .build());

            int rows = repository.deleteByCode("DEL1");

            assertEquals(1, rows);
            List<AccountType> types = repository.findByIsActiveTrueOrderBySortOrder();
            assertTrue(types.stream().noneMatch(a -> "DEL1".equals(a.getCode())));
        }

        @Test
        @DisplayName("should delete by entity")
        void shouldDeleteEntity() {
            repository.insert(AccountTypeCreateRequest.builder()
                    .code("DEL2")
                    .label("Delete Me 2")
                    .sortOrder(1)
                    .isActive(true)
                    .build());
            AccountType entity = AccountType.builder().code("DEL2").build();

            int rows = repository.delete(entity);

            assertEquals(1, rows);
        }

        @Test
        @DisplayName("should return 0 when deleting entity with null code")
        void shouldHandleNullCodeDelete() {
            assertEquals(0, repository.delete(AccountType.builder().build()));
        }
    }
}
