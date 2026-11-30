package com.mayureshpatel.pfdataservice.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mayureshpatel.pfdataservice.BaseIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class OpenApiOperationIdIntegrationTest extends BaseIntegrationTest {

    private static final Pattern NUMBERED_SUFFIX = Pattern.compile(".*_\\d+$");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("PF-912: every OpenAPI operationId is unique and has no springdoc _<n> suffix")
    void operationIdsAreUniqueAndUnnumbered() throws Exception {
        String body = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode paths = objectMapper.readTree(body).path("paths");

        List<String> ids = new ArrayList<>();
        paths.forEach(pathItem -> pathItem.forEach(operation -> {
            if (operation.hasNonNull("operationId")) {
                ids.add(operation.get("operationId").asText());
            }
        }));
        Set<String> seen = new HashSet<>();
        List<String> duplicates = ids.stream().filter(id -> !seen.add(id)).sorted().toList();
        List<String> numbered = ids.stream().filter(id -> NUMBERED_SUFFIX.matcher(id).matches()).sorted().toList();

        assertThat(ids).isNotEmpty();
        assertThat(duplicates).as("duplicated operation ids").isEmpty();
        assertThat(numbered).as("springdoc-numbered operation ids").isEmpty();
    }
}
