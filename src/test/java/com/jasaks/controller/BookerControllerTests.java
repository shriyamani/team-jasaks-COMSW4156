package com.jasaks.controller;

import com.jasaks.model.Booker;
import com.jasaks.repository.BookerRepository;
import com.jasaks.repository.ReservationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Internal integration tests for POST /api/bookers via MockMvc and H2.
 */
@SpringBootTest
@AutoConfigureMockMvc
class BookerControllerTests {

    /** Simulates HTTP requests to the controller. */
    @Autowired
    private MockMvc mockMvc;

    /** Real repo used to seed and verify booker rows. */
    @Autowired
    private BookerRepository bookerRepository;

    /** Cleared before bookers so foreign-key constraints do not fail. */
    @Autowired
    private ReservationRepository reservationRepository;

    /**
     * Clears test data before each test.
     */
    @BeforeEach
    void cleanDatabase() {
        reservationRepository.deleteAll();
        bookerRepository.deleteAll();
    }

    /**
     * Checks that a valid POST /api/bookers request returns 201 and saves.
     *
     * @throws Exception if the MockMvc request fails
     */
    @Test
    void registerBookerReturnsCreated() throws Exception {
        final String body = """
                {
                  "bookerId": "booker-1",
                  "name": "Alice Smith"
                }
                """;

        mockMvc.perform(post("/api/bookers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookerId").value("booker-1"))
                .andExpect(jsonPath("$.name").value("Alice Smith"));

        assertTrue(bookerRepository.existsById("booker-1"));
    }

    /**
     * Checks that registering an already-existing bookerId returns 409.
     *
     * @throws Exception if the MockMvc request fails
     */
    @Test
    void registerBookerDuplicateIdReturnsConflict() throws Exception {
        bookerRepository.save(new Booker("booker-1", "Existing User"));

        final String body = """
                {
                  "bookerId": "booker-1",
                  "name": "Duplicate User"
                }
                """;

        mockMvc.perform(post("/api/bookers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict());
    }

    /**
     * Checks that blank bookerId or name fields return 400 Bad Request.
     *
     * @throws Exception if the MockMvc request fails
     */
    @Test
    void registerBookerBlankFieldsReturnsBadRequest() throws Exception {
        final String body = """
                {
                  "bookerId": "",
                  "name": ""
                }
                """;

        mockMvc.perform(post("/api/bookers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }
}
