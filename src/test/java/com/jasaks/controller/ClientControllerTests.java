package com.jasaks.controller;

import com.jasaks.repository.ClientRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests for POST /api/clients via MockMvc and H2.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ClientControllerTests {

    /** Maximum allowed client name length. */
    private static final int MAX_NAME_LENGTH = 100;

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
     * Checks that two client registrations receive different clientIds.
     *
     * @throws Exception if the MockMvc request fails
     */
    @Test
    void twoRegistrationsGetDifferentClientIds() throws Exception {
        final String body = """
                {
                  "name": "Client App"
                }
                """;

        final MvcResult firstResult = mockMvc.perform(post("/api/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        final MvcResult secondResult = mockMvc.perform(post("/api/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();

        final String firstId = JsonPath.read(
                firstResult.getResponse().getContentAsString(), "$.clientId");
        final String secondId = JsonPath.read(
                secondResult.getResponse().getContentAsString(), "$.clientId");

        assertNotEquals(firstId, secondId);
        assertEquals(2, clientRepository.count());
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
                  "name": "   "
                }
                """;

        mockMvc.perform(post("/api/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    /**
     * Checks that a client name longer than 100 characters returns 400.
     *
     * @throws Exception if the MockMvc request fails
     */
    @Test
    void registerClientNameExceedingLimitReturnsBadRequest()
            throws Exception {
        final String tooLongName = "a".repeat(MAX_NAME_LENGTH + 1);
        final String body = """
                {
                  "name": "%s"
                }
                """.formatted(tooLongName);

        mockMvc.perform(post("/api/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    /**
     * Checks that a client name of exactly 100 characters is accepted (201).
     *
     * @throws Exception if the MockMvc request fails
     */
    @Test
    void registerClientNameAtLimitReturnsCreated() throws Exception {
        final String maxLengthName = "a".repeat(MAX_NAME_LENGTH);
        final String body = """
                {
                  "name": "%s"
                }
                """.formatted(maxLengthName);

        mockMvc.perform(post("/api/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value(maxLengthName))
                .andExpect(jsonPath("$.clientId").isNotEmpty());
    }

    /**
     * Checks that a malformed JSON body returns 400.
     *
     * @throws Exception if the MockMvc request fails
     */
    @Test
    void registerClientMalformedJsonReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": "))
                .andExpect(status().isBadRequest());
    }

    /**
     * Checks that a request with no body returns 400.
     *
     * @throws Exception if the MockMvc request fails
     */
    @Test
    void registerClientMissingBodyReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/clients")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
    }
}
