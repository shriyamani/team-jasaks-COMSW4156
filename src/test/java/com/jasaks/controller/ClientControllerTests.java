package com.jasaks.controller;

import com.jasaks.repository.ClientRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests for POST /api/clients via MockMvc and H2.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ClientControllerTests {

    /** Simulates HTTP requests without starting a real server. */
    @Autowired
    private MockMvc mockMvc;

    /** Real H2-backed repository for registered clients. */
    @Autowired
    private ClientRepository clientRepository;

    /**
     * Clears registered clients before each test.
     */
    @BeforeEach
    void cleanDatabase() {
        clientRepository.deleteAll();
    }

    /**
     * Checks that POST /api/clients returns 201 and generates a clientId.
     *
     * @throws Exception if the MockMvc request fails
     */
    @Test
    void registerClientReturnsCreated() throws Exception {
        final String body = """
                {
                  "name": "Annie Booking Client"
                }
                """;

        mockMvc.perform(post("/api/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clientId").isNotEmpty())
                .andExpect(jsonPath("$.name").value("Annie Booking Client"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());

        assertEquals(1, clientRepository.count());
    }

    /**
     * Checks that a blank client name returns 400 Bad Request.
     *
     * @throws Exception if the MockMvc request fails
     */
    @Test
    void registerClientBlankNameReturnsBadRequest() throws Exception {
        final String body = """
                {
                  "name": ""
                }
                """;

        mockMvc.perform(post("/api/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }
}
