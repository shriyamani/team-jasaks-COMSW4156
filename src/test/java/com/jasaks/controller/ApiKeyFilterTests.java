package com.jasaks.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Tests the API key check with a key configured. The other test classes
 * run with no key, which also shows that the check is off by default.
 */
@SpringBootTest(properties = "API_KEY=test-key")
@AutoConfigureMockMvc
class ApiKeyFilterTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void acceptsARequestWithTheRightKey() throws Exception {
        mockMvc.perform(get("/api/spaces").header("X-API-Key", "test-key"))
                .andExpect(status().isOk());
    }

    @Test
    void rejectsARequestWithNoKey() throws Exception {
        mockMvc.perform(get("/api/spaces"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail")
                        .value("Missing or invalid API key"));
    }

    @Test
    void rejectsARequestWithTheWrongKey() throws Exception {
        mockMvc.perform(get("/api/spaces").header("X-API-Key", "wrong"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void letsCorsPreflightThroughWithoutAKey() throws Exception {
        mockMvc.perform(options("/api/spaces")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers",
                                "X-API-Key"))
                .andExpect(status().isOk());
    }
}
