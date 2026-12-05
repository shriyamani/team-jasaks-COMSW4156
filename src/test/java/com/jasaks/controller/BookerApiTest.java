package com.jasaks.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jasaks.support.ApiTestBase;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/**
 * API tests for /api/bookers.
 *
 * One nested class per endpoint:
 *  - GetBooker: GET /api/bookers/{bookerId}
 *  - RegisterBooker: POST /api/bookers
 *
 * Both use ApiTestBase's fixture, which already has booker1 and booker2.
 * Every test runs in a transaction that is rolled back.
 */
class BookerApiTest extends ApiTestBase {

    /** A string of n copies of character c. */
    private static String repeat(final char c, final int n) {
        return String.valueOf(c).repeat(n);
    }

    /** POST /api/bookers with the given id and name, both as JSON strings. */
    private ResultActions register(final String bookerId, final String name)
            throws Exception {
        return postJson("/api/bookers", """
                {"bookerId": "%s", "name": "%s"}
                """.formatted(bookerId, name));
    }

    /**
     * API tests for GET /api/bookers/{bookerId}.
     */
    @Nested
    class GetBooker {

        /** Valid partition for returning a bookerId that is registered. */
        @Test
        void returnsARegisteredBooker() throws Exception {
            mvc.perform(get("/api/bookers/{id}", "booker1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.bookerId").value("booker1"))
                    .andExpect(jsonPath("$.name")
                            .value(booker1.getName()));
        }

        /** Invalid partition for a bookerId that is not registered and cannot be found. */
        @Test
        void returnsNotFoundForAnUnknownId() throws Exception {
            mvc.perform(get("/api/bookers/{id}", "nobody"))
                    .andExpect(status().isNotFound())
                    .andExpect(content().contentTypeCompatibleWith(
                            MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.detail")
                            .value("Booker not found: nobody"));
        }

        /** Invalid partition for registered bookerId given but in different case. */
        @Test
        void idsAreCaseSensitive() throws Exception {
            mvc.perform(get("/api/bookers/{id}", "BOOKER1"))
                    .andExpect(status().isNotFound());
        }
    }

    /**
     * API tests for POST /api/bookers.
     *
     * bookerId: required, 1 to 64 characters, only letters, digits,
     * dots, underscores and hyphens, and not already taken.
     * name: required, 1 to 100 characters.
     */
    @Nested
    class RegisterBooker {

        /** Valid partition for a new booker request body, with valid bookerId and name. */
        @Test
        void registersANewBooker() throws Exception {
            register("booker3", "Janice Wong")
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.bookerId").value("booker3"))
                    .andExpect(jsonPath("$.name").value("Janice Wong"));

            assertEquals("Janice Wong",
                    bookers.findById("booker3").orElseThrow().getName());
        }

        /** Valid partition for a GET request for a registered booker. */
        @Test
        void aRegisteredBookerCanBeLookedUp() throws Exception {
            register("booker3", "Janice Wong").andExpect(status().isCreated());

            mvc.perform(get("/api/bookers/{id}", "booker3"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("Janice Wong"));
        }

        /** Valid partition for a registered booker to be able to POST a reservation for a space. */
        @Test
        void aRegisteredBookerCanBookASpace() throws Exception {
            register("booker3", "Janice Wong").andExpect(status().isCreated());

            book("booker3", room.getSpaceId(), at("10:00"), at("12:00"), 2)
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.bookerId").value("booker3"));
        }

        /** Valid boundary partition for bookerId made with 1 character and allowed special characters. */
        @ParameterizedTest(name = "bookerId \"{0}\"")
        @ValueSource(strings = {"a", "A.b_c-9", "x.y"})
        void acceptsEveryAllowedCharacter(final String bookerId)
                throws Exception {
            register(bookerId, "Janice Wong").andExpect(status().isCreated());
        }

        /** Valid boundary partition for bookerId of exactly 64 characters, the max allowed. */
        @Test // E13-5
        void acceptsABookerIdOfExactly64Characters() throws Exception {
            register(repeat('b', 64), "Janice Wong")
                    .andExpect(status().isCreated());
        }

        /** Invalid boundary partition for bookerId of more than 64 characters. */
        @Test
        void rejectsABookerIdOf65Characters() throws Exception {
            register(repeat('b', 65), "Janice Wong")
                    .andExpect(status().isBadRequest());
        }

        /** Invalid boundary partition for bookerId containing unallowed characters, or are only spaces. */
        @ParameterizedTest(name = "bookerId \"{0}\"")
        @ValueSource(strings = {"janice wong", "janice@uni", "wong/1", "wóng", "  "})
        void rejectsABookerIdWithADisallowedCharacter(final String bookerId)
                throws Exception {
            register(bookerId, "Janice Wong")
                    .andExpect(status().isBadRequest());
        }

        /** Invalid boundary partition for bookerId that is empty string. */
        @Test
        void rejectsAnEmptyBookerId() throws Exception {
            register("", "Janice Wong").andExpect(status().isBadRequest());
        }

        /** Invalid boundary partition for bookerId that is missing. */
        @Test
        void rejectsAMissingBookerId() throws Exception {
            postJson("/api/bookers", """
                    {"name": "Janice Wong"}
                    """).andExpect(status().isBadRequest());
        }

        /** Invalid partition for bookerId that is already registered. */
        @Test
        void rejectsATakenBookerIdAndKeepsTheOriginal() throws Exception {
            register("booker1", "Someone Else")
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail")
                            .value("Booker already exists: booker1"));

            assertEquals(booker1.getName(),
                    bookers.findById("booker1").orElseThrow().getName());
        }

        /** Valid partition for bookerId that is registered but given in a different case. */
        @Test
        void anIdThatDiffersOnlyInCaseIsADifferentBooker() throws Exception {
            register("Booker1", "Janice Wong").andExpect(status().isCreated());
        }

        /** Valid boundary partition for booker name that is between 1 and 100 characters. */
        @Test
        void acceptsANameOfOneAndOfExactly100Characters() throws Exception {
            register("booker3", "W").andExpect(status().isCreated());
            register("booker4", repeat('n', 100))
                    .andExpect(status().isCreated());
        }

        /** Invalid boundary partition for booker name that is more than 100 characters. */
        @Test
        void rejectsANameOf101Characters() throws Exception {
            register("booker3", repeat('n', 101))
                    .andExpect(status().isBadRequest());
        }

        /** Invalid partition for a name that is empty string or only spaces. */
        @ParameterizedTest(name = "name \"{0}\"")
        @ValueSource(strings = {"", "   "})
        void rejectsABlankName(final String name) throws Exception {
            register("booker3", name).andExpect(status().isBadRequest());
        }

        /** Invalid partition for booker name that is missing/not given. */
        @Test
        void rejectsAMissingName() throws Exception {
            postJson("/api/bookers", """
                    {"bookerId": "booker3"}
                    """).andExpect(status().isBadRequest());
        }

        /** Invalid partition for booker request body using malformed JSON. */
        @Test
        void rejectsMalformedJson() throws Exception {
            postJson("/api/bookers", "{not json")
                    .andExpect(status().isBadRequest());
        }

        /** Invalid partition for booker request body whose content type is not JSON format. */
        @Test
        void rejectsABodyThatIsNotJson() throws Exception {
            mvc.perform(post("/api/bookers")
                            .contentType(MediaType.TEXT_PLAIN)
                            .content("booker3"))
                    .andExpect(status().isUnsupportedMediaType());
        }

        /** Invalid partition for booker request body that does not get saved. */
        @Test
        void aRejectedRegistrationSavesNothing() throws Exception {
            register("booker3", "").andExpect(status().isBadRequest());

            mvc.perform(get("/api/bookers/{id}", "booker3"))
                    .andExpect(status().isNotFound());
        }
    }
}
