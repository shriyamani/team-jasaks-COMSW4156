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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Internal integration tests for /api/bookers via MockMvc and H2.
 */
@SpringBootTest
@AutoConfigureMockMvc
class BookerControllerTests {

    /** Maximum allowed bookerId length. */
    private static final int MAX_ID_LENGTH = 64;

    /** Maximum allowed booker name length. */
    private static final int MAX_NAME_LENGTH = 100;

    /** Simulates HTTP requests to the controller without a real server. */
    @Autowired
    private MockMvc mockMvc;

    /** Real H2-backed repository used to seed and verify booker rows. */
    @Autowired
    private BookerRepository bookerRepository;

    /** Cleared before bookers so foreign-key constraints do not fail. */
    @Autowired
    private ReservationRepository reservationRepository;

    /**
     * Clears test data before each test so tests stay independent.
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
                  "bookerId": "booker-1.test_user",
                  "name": "Alice Smith"
                }
                """;

        mockMvc.perform(post("/api/bookers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookerId").value("booker-1.test_user"))
                .andExpect(jsonPath("$.name").value("Alice Smith"));

        assertTrue(bookerRepository.existsById("booker-1.test_user"));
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
     * Checks that a blank bookerId with a valid name returns 400.
     *
     * @throws Exception if the MockMvc request fails
     */
    @Test
    void registerBookerBlankIdWithValidNameReturnsBadRequest()
            throws Exception {
        final String body = """
                {
                  "bookerId": "   ",
                  "name": "Alice Smith"
                }
                """;

        mockMvc.perform(post("/api/bookers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    /**
     * Checks that a valid bookerId with a blank name returns 400.
     *
     * @throws Exception if the MockMvc request fails
     */
    @Test
    void registerBookerValidIdWithBlankNameReturnsBadRequest()
            throws Exception {
        final String body = """
                {
                  "bookerId": "alice",
                  "name": "   "
                }
                """;

        mockMvc.perform(post("/api/bookers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    /**
     * Checks that bookerIds with trailing spaces or invalid chars fail.
     *
     * @throws Exception if the MockMvc request fails
     */
    @Test
    void registerBookerInvalidIdPatternReturnsBadRequest() throws Exception {
        final String trailingSpaceBody = """
                {
                  "bookerId": "alice ",
                  "name": "Alice"
                }
                """;
        final String invalidCharBody = """
                {
                  "bookerId": "alice@test",
                  "name": "Alice"
                }
                """;

        mockMvc.perform(post("/api/bookers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(trailingSpaceBody))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/bookers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidCharBody))
                .andExpect(status().isBadRequest());
    }

    /**
     * Checks that a bookerId longer than 64 characters returns 400.
     *
     * @throws Exception if the MockMvc request fails
     */
    @Test
    void registerBookerIdExceedingLimitReturnsBadRequest() throws Exception {
        final String tooLongId = "a".repeat(MAX_ID_LENGTH + 1);
        final String body = """
                {
                  "bookerId": "%s",
                  "name": "Alice"
                }
                """.formatted(tooLongId);

        mockMvc.perform(post("/api/bookers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    /**
     * Checks that a booker name longer than 100 characters returns 400.
     *
     * @throws Exception if the MockMvc request fails
     */
    @Test
    void registerBookerNameExceedingLimitReturnsBadRequest()
            throws Exception {
        final String tooLongName = "a".repeat(MAX_NAME_LENGTH + 1);
        final String body = """
                {
                  "bookerId": "alice",
                  "name": "%s"
                }
                """.formatted(tooLongName);

        mockMvc.perform(post("/api/bookers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    /**
     * Checks that a bookerId of exactly 64 characters is accepted (201).
     *
     * @throws Exception if the MockMvc request fails
     */
    @Test
    void registerBookerIdAtLimitReturnsCreated() throws Exception {
        final String maxLengthId = "a".repeat(MAX_ID_LENGTH);
        final String body = """
                {
                  "bookerId": "%s",
                  "name": "Alice"
                }
                """.formatted(maxLengthId);

        mockMvc.perform(post("/api/bookers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookerId").value(maxLengthId));

        assertTrue(bookerRepository.existsById(maxLengthId));
    }

    /**
     * Checks that a one-character bookerId, the shortest valid ID,
     * is accepted (201).
     *
     * @throws Exception if the MockMvc request fails
     */
    @Test
    void registerBookerSingleCharacterIdReturnsCreated() throws Exception {
        final String body = """
                {
                  "bookerId": "a",
                  "name": "Alice"
                }
                """;

        mockMvc.perform(post("/api/bookers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookerId").value("a"));
    }

    /**
     * Checks that a booker name of exactly 100 characters is accepted (201).
     *
     * @throws Exception if the MockMvc request fails
     */
    @Test
    void registerBookerNameAtLimitReturnsCreated() throws Exception {
        final String maxLengthName = "a".repeat(MAX_NAME_LENGTH);
        final String body = """
                {
                  "bookerId": "alice",
                  "name": "%s"
                }
                """.formatted(maxLengthName);

        mockMvc.perform(post("/api/bookers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value(maxLengthName));
    }

    /**
     * Checks that a malformed JSON body returns 400.
     *
     * @throws Exception if the MockMvc request fails
     */
    @Test
    void registerBookerMalformedJsonReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/bookers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookerId\": \"alice\", "))
                .andExpect(status().isBadRequest());
    }

    /**
     * Checks that a request with no body returns 400.
     *
     * @throws Exception if the MockMvc request fails
     */
    @Test
    void registerBookerMissingBodyReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/bookers")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
    }

    /**
     * Checks that GET /api/bookers/{bookerId} returns 200 when found.
     *
     * @throws Exception if the MockMvc request fails
     */
    @Test
    void getBookerReturnsOk() throws Exception {
        bookerRepository.save(new Booker("alice", "Alice Smith"));

        mockMvc.perform(get("/api/bookers/alice"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookerId").value("alice"))
                .andExpect(jsonPath("$.name").value("Alice Smith"));
    }

    /**
     * Checks that GET /api/bookers/{bookerId} returns 404 when missing.
     *
     * @throws Exception if the MockMvc request fails
     */
    @Test
    void getBookerNotFoundReturnsNotFound() throws Exception {
        mockMvc.perform(get("/api/bookers/unknown-booker"))
                .andExpect(status().isNotFound());
    }
}
