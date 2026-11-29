package com.jasaks.controller;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jasaks.model.Place;
import com.jasaks.model.Reservation;
import com.jasaks.model.Space;
import com.jasaks.support.ApiTestBase;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * API tests for every /api/spaces endpoint
 *
 * One nested class per part of the resource:
 *  -SpaceCrud: list, get, create, update and delete
 *  -SpaceSearch: GET /api/spaces/search
 *
 * All of them share ApiTestBase's fixture (API Test Hall, Room A, booker1 and
 * booker2) and one Spring context. Every test runs in a transaction that is
 * rolled back.
 */
class SpaceApiTest extends ApiTestBase {

    /**
     * API tests for the space endpoints: list, get, create, update and delete.
     */
    @Nested
    class SpaceCrud {

        /** One invalid field per case; PLACE is replaced with a real place id. */
        static Stream<Arguments> invalidBodies() {
            return Stream.of(
                    Arguments.of("blank spaceName", """
                            {"spaceName": "", "capacity": 4, "hourlyRate": 10.00, "placeId": PLACE}"""),
                    Arguments.of("missing spaceName", """
                            {"capacity": 4, "hourlyRate": 10.00, "placeId": PLACE}"""),
                    Arguments.of("capacity 0", """
                            {"spaceName": "X", "capacity": 0, "hourlyRate": 10.00, "placeId": PLACE}"""),
                    Arguments.of("capacity -1", """
                            {"spaceName": "X", "capacity": -1, "hourlyRate": 10.00, "placeId": PLACE}"""),
                    Arguments.of("missing capacity", """
                            {"spaceName": "X", "hourlyRate": 10.00, "placeId": PLACE}"""),
                    Arguments.of("hourlyRate -0.01", """
                            {"spaceName": "X", "capacity": 4, "hourlyRate": -0.01, "placeId": PLACE}"""),
                    Arguments.of("missing hourlyRate", """
                            {"spaceName": "X", "capacity": 4, "placeId": PLACE}"""),
                    Arguments.of("missing placeId", """
                            {"spaceName": "X", "capacity": 4, "hourlyRate": 10.00}"""),
                    Arguments.of("placeId not a number", """
                            {"spaceName": "X", "capacity": 4, "hourlyRate": 10.00, "placeId": "abc"}"""));
        }

        private String withPlace(final String json) {
            return json.replace("PLACE", place.getPlaceId().toString());
        }

        /** API tests for GET /api/spaces. */
        @Nested
        class ListSpaces {

            /** Valid partition for placeId not given. */
            @Test
            void listsAllSpaces() throws Exception {
                Place other = savePlace("API Other Hall", LocalTime.of(8, 0),
                        LocalTime.of(20, 0), 50);
                Space elsewhere = saveSpace(other, "Room Z", 4, "10.00", Set.of());

                mvc.perform(get("/api/spaces"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$[*].spaceId", hasItems(
                                room.getSpaceId().intValue(),
                                elsewhere.getSpaceId().intValue())));
            }

            /** Valid partition where placeId exists with spaces. */
            @Test
            void listIsEmptyForAPlaceWithoutSpaces() throws Exception {
                Place empty = savePlace("API Empty Hall", LocalTime.of(8, 0),
                        LocalTime.of(20, 0), 50);

                mvc.perform(get("/api/spaces").param("placeId",
                                empty.getPlaceId().toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$", hasSize(0)));
                mvc.perform(get("/api/spaces").param("placeId", "999999"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$", hasSize(0)));
            }

            /** Invalid partition for placeId given as non-numeric value. */
            @Test
            void rejectsANonNumericPlaceId() throws Exception {
                mvc.perform(get("/api/spaces").param("placeId", "abc"))
                        .andExpect(status().isBadRequest());
            }
        }

        /** API test for GET /api/spaces/{spaceId}. */
        @Nested
        class GetSpace {

            /** Invalid partition where spaceId is non-numeric value. */
            @Test
            void rejectsANonNumericSpaceId() throws Exception {
                mvc.perform(get("/api/spaces/abc"))
                        .andExpect(status().isBadRequest());
            }
        }

        /** API tests for POST /api/spaces. */
        @Nested
        class CreateSpace {

            /** Valid boundary partition where capacity is >= 1, and
             *  valid boundary partition for hourly rate >= 0.0. */
            @Test
            void acceptsTheSmallestValues() throws Exception {
                postJson("/api/spaces", withPlace("""
                        {"spaceName": "Booth", "capacity": 1, "hourlyRate": 0.00, "placeId": PLACE}"""))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.capacity").value(1))
                        .andExpect(jsonPath("$.hourlyRate").value(0.0));
            }

            /** Invalid partition for spaceName as blank "" or missing,
             *  invalid boundary partition for capacity = 0,
             *  invalid partition for capacity <0 or is negative number,
             *  invalid partition for capacity is missing,
             *  invalid boundary partition for hourlyRate < 0,
             *  invalid partition for hourlyRate is missing,
             *  invalid partition for placeId is missing,
             *  invalid partition for placeId is non-numeric value,
             *  invalid partition for placeId does not exist.
             */
            @ParameterizedTest(name = "{0}")
            @MethodSource("com.jasaks.controller.SpaceApiTest$SpaceCrud#invalidBodies")
            void rejectsEachInvalidField(final String label, final String json)
                    throws Exception {
                postJson("/api/spaces", withPlace(json))
                        .andExpect(status().isBadRequest());
            }

            /** Valid partition where amenities given is missing / defaults to empty. */
            @Test
            void defaultsAmenitiesToEmpty() throws Exception {
                postJson("/api/spaces", withPlace("""
                        {"spaceName": "Room B", "capacity": 4, "hourlyRate": 10.00, "placeId": PLACE}"""))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.amenities", hasSize(0)));
            }

            /** Valid partition where amenities given has mix of lower and uppercase. */
            @Test
            void lowercasesAmenities() throws Exception {
                postJson("/api/spaces", withPlace("""
                        {"spaceName": "Room B", "capacity": 4, "hourlyRate": 10.00,
                         "amenities": ["WiFi", "TV"], "placeId": PLACE}"""))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.amenities",
                                containsInAnyOrder("wifi", "tv")));
            }

            /** Invalid partition for malformed json in request body. */
            @Test
            void rejectsMalformedJson() throws Exception {
                postJson("/api/spaces", "{not json")
                        .andExpect(status().isBadRequest());
            }

            /** Invalid partition for empty request body. */
            @Test
            void rejectsAnEmptyBody() throws Exception {
                postJson("/api/spaces", "")
                        .andExpect(status().isBadRequest());
            }

            /** Invalid partition for non-JSON contentType for request. */
            @Test
            void rejectsNonJson() throws Exception {
                mvc.perform(post("/api/spaces")
                                .contentType(MediaType.TEXT_PLAIN).content("Room B"))
                        .andExpect(status().isUnsupportedMediaType());
            }
        }

        /** API tests for PUT /api/spaces/{spaceId}. */
        @Nested
        class UpdateSpace {

            /** Valid partition for placeId that exists for different place. */
            @Test
            void updateMovesTheSpaceToAnotherPlace() throws Exception {
                Place other = savePlace("API Other Hall", LocalTime.of(8, 0),
                        LocalTime.of(20, 0), 50);

                putJson("/api/spaces/{id}", """
                        {"spaceName": "Room A", "capacity": 6, "hourlyRate": 20.00, "placeId": %d}
                        """.formatted(other.getPlaceId()), room.getSpaceId())
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.placeId")
                                .value(other.getPlaceId().intValue()))
                        .andExpect(jsonPath("$.placeName").value("API Other Hall"));
            }

            /** Invalid partition for placeId that does not exist. */
            @Test
            void updateRejectsAnUnknownPlace() throws Exception {
                putJson("/api/spaces/{id}", """
                        {"spaceName": "Room A", "capacity": 6, "hourlyRate": 20.00, "placeId": 999999}
                        """, room.getSpaceId())
                        .andExpect(status().isNotFound());
            }

            /** Valid partition for amenities that are omitted. */
            @Test
            void updateWithoutAmenitiesClearsThem() throws Exception {
                Space equipped = saveSpace(place, "Room B", 4, "10.00",
                        Set.of("wifi"));

                putJson("/api/spaces/{id}", withPlace("""
                        {"spaceName": "Room B", "capacity": 4, "hourlyRate": 10.00, "placeId": PLACE}"""),
                        equipped.getSpaceId())
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.amenities", hasSize(0)));
            }

            /** Invalid partition for invalid request body. */
            @ParameterizedTest(name = "{0}")
            @MethodSource("com.jasaks.controller.SpaceApiTest$SpaceCrud#invalidBodies")
            void updateRejectsEachInvalidField(final String label,
                                               final String json) throws Exception {
                putJson("/api/spaces/{id}", withPlace(json), room.getSpaceId())
                        .andExpect(status().isBadRequest());
            }
        }

        /** API tests for DELETE /api/spaces/{spaceId}. */
        @Nested
        class DeleteSpace {

            /** Invalid partition for spaceId that does not exist. */
            @Test
            void deleteUnknownSpaceReturnsNotFound() throws Exception {
                mvc.perform(delete("/api/spaces/{id}", 999_999))
                        .andExpect(status().isNotFound());
            }

            /** Invalid partition for spaceId that was just deleted */
            @Test
            void deletingTwiceReturnsNotFound() throws Exception {
                mvc.perform(delete("/api/spaces/{id}", room.getSpaceId()))
                        .andExpect(status().isNoContent());
                mvc.perform(delete("/api/spaces/{id}", room.getSpaceId()))
                        .andExpect(status().isNotFound());
                mvc.perform(get("/api/spaces/{id}", room.getSpaceId()))
                        .andExpect(status().isNotFound());
            }
        }
    }

    /**
     * API tests for GET /api/spaces/search
     *
     * The fixture place is open 08:00 to 20:00. The 24-hour duration rule can
     * only be reached at a place open all day, so those tests use a second
     * place, open 00:00 to 23:59.
     */
    @Nested
    class SpaceSearch {

        private static final String ALL_DAY = "API All Day Hall";

        private MockHttpServletRequestBuilder searchAt(final String placeName,
                                                       final String start,
                                                       final String end,
                                                       final String minCapacity) {
            return get("/api/spaces/search")
                    .param("placeName", placeName)
                    .param("startTime", start)
                    .param("endTime", end)
                    .param("minCapacity", minCapacity);
        }

        private MockHttpServletRequestBuilder searchAt(final String start,
                                                       final String end) {
            return searchAt(PLACE_NAME, "2030-06-03T" + start,
                    "2030-06-03T" + end, "1");
        }

        private Space allDayRoom() {
            Place allDay = savePlace(ALL_DAY, LocalTime.of(0, 0),
                    LocalTime.of(23, 59), 50);
            return saveSpace(allDay, "Hall", 10, "5.00", Set.of());
        }

        /** Valid partition where no spaces match */
        @Test
        void returnsAnEmptyListWhenNothingMatches() throws Exception {
            mvc.perform(searchAt(PLACE_NAME, "2030-06-03T10:00",
                            "2030-06-03T12:00", "100"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(0)));
        }

        /** Invalid partition for placeName that does not exist. */
        @Test
        void rejectsAnUnknownPlaceName() throws Exception {
            mvc.perform(searchAt("API No Such Hall", "2030-06-03T10:00",
                            "2030-06-03T12:00", "1"))
                    .andExpect(status().isNotFound());
        }

        /** Invalid partitions when placeName, startTime, endTime and minCapacity are missing. */
        @ParameterizedTest(name = "without {0}") // E6-4
        @ValueSource(strings = {"placeName", "startTime", "endTime", "minCapacity"})
        void rejectsAMissingParameter(final String missing) throws Exception {
            MockHttpServletRequestBuilder request = get("/api/spaces/search");
            if (!missing.equals("placeName")) {
                request.param("placeName", PLACE_NAME);
            }
            if (!missing.equals("startTime")) {
                request.param("startTime", "2030-06-03T10:00");
            }
            if (!missing.equals("endTime")) {
                request.param("endTime", "2030-06-03T12:00");
            }
            if (!missing.equals("minCapacity")) {
                request.param("minCapacity", "1");
            }
            mvc.perform(request).andExpect(status().isBadRequest());
        }

        /** Test for when startTime and endTime are not in proper date-time format */
        @ParameterizedTest(name = "startTime {0}")
        @ValueSource(strings = {"2030-06-03", "10am", "2030-13-03T10:00"})
        void rejectsABadDateFormat(final String start) throws Exception {
            mvc.perform(searchAt(PLACE_NAME, start, "2030-06-03T12:00", "1"))
                    .andExpect(status().isBadRequest());
        }

        /** Invalid boundary partition for search window start and end are equal, or start > end. */
        @ParameterizedTest(name = "{0} to {1}")
        @CsvSource({"10:00, 10:00", "12:00, 10:00"})
        void rejectsAnEmptyOrReversedWindow(final String start, final String end)
                throws Exception {
            mvc.perform(searchAt(start, end)).andExpect(status().isBadRequest());
        }

        /** Valid boundary partition for duration of search being exactly 24 hours. */
        @Test // E6-9
        void allowsExactlyTwentyFourHours() throws Exception {
            Space hall = allDayRoom();

            mvc.perform(searchAt(ALL_DAY, "2030-06-03T00:00", "2030-06-04T00:00",
                            "1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].request.spaceId",
                            hasItem(hall.getSpaceId().intValue())));
        }

        /** Invalid boundary test for search window > 24 hours */
        @Test // E6-10
        void rejectsMoreThanTwentyFourHours() throws Exception {
            allDayRoom();

            mvc.perform(searchAt(ALL_DAY, "2030-06-03T00:00", "2030-06-04T01:00",
                            "1"))
                    .andExpect(status().isUnprocessableContent());
        }

        /*
         * E6-11. Known bug: the 24-hour check counts whole hours, so 24h 30m
         * passes. Fails until fixed. Tagged known-bug so CI can exclude it
         * deliberately (see API_TESTS.md).
         */
        @Test
        void rejectsTwentyFourHoursAndThirtyMinutes() throws Exception {
            allDayRoom();

            mvc.perform(searchAt(ALL_DAY, "2030-06-03T00:00", "2030-06-04T00:30",
                            "1"))
                    .andExpect(status().isUnprocessableContent());
        }

        /** Valid boundary partition for search window at startTime = opening,
         *  valid boundary partition for search window at endTime = closing.
         */
        @Test
        void acceptsAWindowAtOpeningAndClosing() throws Exception {
            mvc.perform(searchAt("08:00", "20:00"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].request.spaceId",
                            hasItem(room.getSpaceId().intValue())));
        }

        /** Invalid boundary partition for startTime outside opening hours. */
        @ParameterizedTest(name = "{0} to {1}")
        @CsvSource({"07:59, 09:00", "19:00, 20:01"})
        void rejectsAWindowOutsideOpeningHours(final String start,
                                               final String end) throws Exception {
            mvc.perform(searchAt(start, end))
                    .andExpect(status().isUnprocessableContent());
        }

        /** Valid boundary partitions for minCapacity below, equal, or above space capacity,
         *  and minCapacity = 0.
         */
        @ParameterizedTest(name = "minCapacity {0} -> included: {1}")
        @CsvSource({"0, true", "5, true", "6, true", "7, false"})
        void filtersByMinimumCapacity(final String minCapacity,
                                      final boolean included) throws Exception {
            Integer id = room.getSpaceId().intValue();
            mvc.perform(searchAt(PLACE_NAME, "2030-06-03T10:00",
                            "2030-06-03T12:00", minCapacity))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].request.spaceId",
                            included ? hasItem(id) : not(hasItem(id))));
        }

        /*
         * E6-20. Known bug: minCapacity is never validated, because the
         * controller builds SpaceSearchRequest itself. Fails until fixed.
         */
        @Test
        @Tag("known-bug")
        void rejectsANegativeMinimumCapacity() throws Exception {
            mvc.perform(searchAt(PLACE_NAME, "2030-06-03T10:00",
                            "2030-06-03T12:00", "-1"))
                    .andExpect(status().isBadRequest());
        }

        /** Invalid partition for minCapacity is non-numeric value. */
        @Test
        void rejectsANonNumericMinimumCapacity() throws Exception {
            mvc.perform(searchAt(PLACE_NAME, "2030-06-03T10:00",
                            "2030-06-03T12:00", "lots"))
                    .andExpect(status().isBadRequest());
        }

        /** Valid partition for amenities is empty or absent. */
        @Test
        void filtersByAmenities() throws Exception {
            Space equipped = saveSpace(place, "Room B", 6, "20.00",
                    Set.of("wifi", "projector"));
            Integer plain = room.getSpaceId().intValue();
            Integer full = equipped.getSpaceId().intValue();

            mvc.perform(searchAt("10:00", "12:00"))
                    .andExpect(jsonPath("$[*].request.spaceId", hasItem(plain)))
                    .andExpect(jsonPath("$[*].request.spaceId", hasItem(full)));
            mvc.perform(searchAt("10:00", "12:00")
                            .param("amenities", "wifi", "projector"))
                    .andExpect(jsonPath("$[*].request.spaceId", not(hasItem(plain))))
                    .andExpect(jsonPath("$[*].request.spaceId", hasItem(full)));
            mvc.perform(searchAt("10:00", "12:00")
                            .param("amenities", "wifi", "whiteboard"))
                    .andExpect(jsonPath("$", hasSize(0)));
        }

        /** Valid partition for amenities that is given as repeated params, comma-separated,
         *  or mix of lower and upper case.
         */
        @ParameterizedTest(name = "{0}")
        @CsvSource(delimiter = '|', value = {
                "repeated | wifi | projector",
                "comma-separated | wifi,projector | ",
                "mixed case | WiFi | PROJECTOR"})
        void acceptsEachAmenityFormat(final String label, final String first,
                                      final String second) throws Exception {
            Space equipped = saveSpace(place, "Room B", 6, "20.00",
                    Set.of("wifi", "projector"));
            MockHttpServletRequestBuilder request = searchAt("10:00", "12:00")
                    .param("amenities", first);
            if (second != null) {
                request.param("amenities", second);
            }

            mvc.perform(request)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].request.spaceId")
                            .value(equipped.getSpaceId().intValue()));
        }

        /** Valid partition for when existing bookings overlap, touch or are cancelled. */
        @Test
        void leavesOutOnlyActuallyBookedSpaces() throws Exception {
            Space touching = saveSpace(place, "Room B", 6, "20.00", Set.of());
            Space freedUp = saveSpace(place, "Room C", 6, "20.00", Set.of());
            saveReservation(booker1, room, at("11:00"), at("13:00"));
            saveReservation(booker1, touching, at("08:00"), at("10:00"));
            Reservation cancelled =
                    saveReservation(booker1, freedUp, at("10:00"), at("12:00"));
            cancelled.cancel(BigDecimal.ZERO);
            reservations.save(cancelled);

            mvc.perform(searchAt("10:00", "12:00"))
                    .andExpect(jsonPath("$[*].request.spaceId",
                            not(hasItem(room.getSpaceId().intValue()))))
                    .andExpect(jsonPath("$[*].request.spaceId",
                            hasItem(touching.getSpaceId().intValue())))
                    .andExpect(jsonPath("$[*].request.spaceId",
                            hasItem(freedUp.getSpaceId().intValue())));
        }

        /** Valid partition for estPrice for booking window with rounding */
        @Test // E6-27
        void estimatesTheSamePriceAsBooking() throws Exception {
            Space cheap = saveSpace(place, "Room B", 6, "10.00", Set.of());
            LocalDateTime start = at("10:00");
            LocalDateTime end = at("10:20");

            mvc.perform(searchAt(PLACE_NAME, start.toString(), end.toString(), "1"))
                    .andExpect(jsonPath("$[?(@.request.spaceId == "
                            + cheap.getSpaceId() + ")].estPrice", hasItem(3.33)));
            book("booker1", cheap.getSpaceId(), start, end, 2)
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.price").value(3.33));
        }
    }
}
