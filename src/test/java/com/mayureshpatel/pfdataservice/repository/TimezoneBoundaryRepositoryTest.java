package com.mayureshpatel.pfdataservice.repository;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

public abstract class TimezoneBoundaryRepositoryTest extends BaseRepositoryTest {

    @DynamicPropertySource
    static void useNonUtcSessionTimezone(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.hikari.connection-init-sql", () -> "SET timezone='America/New_York'");
    }
}
