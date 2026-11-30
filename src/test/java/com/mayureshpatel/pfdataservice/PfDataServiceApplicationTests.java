package com.mayureshpatel.pfdataservice;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.web.filter.OncePerRequestFilter;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PfDataServiceApplicationTests extends BaseIntegrationTest {

    @Autowired
    private ApplicationContext applicationContext;

    @Test
    void contextLoads() {
    }

    @Test
    void shouldRegisterExactlyOneRequestLoggingFilterBean() {
        String[] beanNames = applicationContext.getBeanNamesForType(OncePerRequestFilter.class);
        List<String> requestLoggingFilterBeans = Arrays.stream(beanNames)
                .filter(name -> applicationContext.getType(name) != null
                        && "RequestLoggingFilter".equals(applicationContext.getType(name).getSimpleName()))
                .toList();

        assertThat(requestLoggingFilterBeans).hasSize(1);
        Class<?> registeredType = applicationContext.getType(requestLoggingFilterBeans.get(0));
        assertThat(registeredType).isNotNull();
        assertThat(registeredType.getName())
                .isEqualTo("com.mayureshpatel.pfdataservice.filter.RequestLoggingFilter");
    }

}
