package com.jasaks.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jasaks.model.Booker;
import com.jasaks.model.Place;
import com.jasaks.model.Reservation;
import com.jasaks.model.ReservationStatus;
import com.jasaks.model.Space;
import com.jasaks.support.ApiTestBase;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * API tests for every /api/reservations endpoint, plus a multi-request lifecycle.
 *
 * One nested class per endpoint:
 *  - ListReservations: GET /api/reservations
 *  - CreateReservation and CreateReservationBoundaries:
 *       POST /api/reservations
 *  - ModifyReservation and ModifyReservationBoundaries:
 *       PATCH /api/reservations/{id}
 *  - CancelReservation: POST /api/reservations/{id}/cancel
 *  - BookingLifecycle: search, book, modify, cancel and search
 *       again, all through HTTP
 *
 * All of them share ApiTestBase's fixture and one Spring context. Every
 * test runs in a transaction that is rolled back.
 */
class ReservationApiTest extends ApiTestBase {

    /**
     * API tests for GET /api/reservations
     *
     * booker1 has two reservations: monday in Room A, 3 June 10:00 to
     * 12:00, and wednesday in Room Z at another place, 5 June 14:00 to
     * 16:00.
     */
    @Nested
    class ListReservations {

        private Place otherPlace;
        private Space roomZ;
        private Reservation monday;
        private Reservation wednesday;

        @BeforeEach
        void saveBooker1Reservations() {
            otherPlace = savePlace("API Other Hall", LocalTime.of(8, 0),
                    LocalTime.of(20, 0), 50);
            roomZ = saveSpace(otherPlace, "Room Z", 6, "20.00", Set.of());
            monday = saveReservation(booker1, room, at("10:00"), at("12:00"));
            wednesday = saveReservation(booker1, roomZ,
                    LocalDateTime.of(2030, 6, 5, 14, 0),
                    LocalDateTime.of(2030, 6, 5, 16, 0));
        }

        private MockHttpServletRequestBuilder listFor(final String userId) {
            return get("/api/reservations").param("userId", userId);
        }

        /** Valid partition for filter with either startDate or endDate given but not both. */
        @Test
        void filtersWithOnlyAStartOrAnEndDate() throws Exception {
            mvc.perform(listFor("booker1").param("startDate", "2030-06-04T00:00"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].reservationId")
                            .value(wednesday.getReservationId().intValue()));
            mvc.perform(listFor("booker1").param("endDate", "2030-06-04T00:00"))
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].reservationId")
                            .value(monday.getReservationId().intValue()));
        }

        /** Valid boundary partition where startDate equals endDate. */
        @Test
        void allowsAnEqualStartAndEndDate() throws Exception {
            mvc.perform(listFor("booker1")
                            .param("startDate", "2030-06-03T11:00")
                            .param("endDate", "2030-06-03T11:00"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(1)));
        }

        /** Invalid partition when startDate or endDate is incorrect format. */
        @Test
        void rejectsABadDateFormat() throws Exception {
            mvc.perform(listFor("booker1").param("startDate", "June 3"))
                    .andExpect(status().isBadRequest());
        }

        /** Boundary partition for filtering out reservation that ends exactly at startDate. */
        @Test
        void excludesAReservationEndingAtStartDate() throws Exception {
            mvc.perform(listFor("booker1")
                            .param("startDate", "2030-06-03T12:00")
                            .param("endDate", "2030-06-04T00:00"))
                    .andExpect(jsonPath("$", hasSize(0)));
        }

        /** Boundary partition for filtering out reservation that starts exactly at endDate. */
        @Test
        void excludesAReservationStartingAtEndDate() throws Exception {
            mvc.perform(listFor("booker1")
                            .param("startDate", "2030-06-03T00:00")
                            .param("endDate", "2030-06-03T10:00"))
                    .andExpect(jsonPath("$", hasSize(0)));
        }

        /** Valid partition for combined filters placeId, spaceId and dates. */
        @Test
        void combinesAllFilters() throws Exception {
            mvc.perform(listFor("booker1")
                            .param("startDate", "2030-06-01T00:00")
                            .param("endDate", "2030-06-30T00:00")
                            .param("placeId", otherPlace.getPlaceId().toString())
                            .param("spaceId", roomZ.getSpaceId().toString()))
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].reservationId")
                            .value(wednesday.getReservationId().intValue()));
            // A space that isn't in the place matches nothing.
            mvc.perform(listFor("booker1")
                            .param("placeId", otherPlace.getPlaceId().toString())
                            .param("spaceId", room.getSpaceId().toString()))
                    .andExpect(jsonPath("$", hasSize(0)));
        }

        /** Valid partition for filtering canceled reservations. */
        @Test
        void includesCancelledReservations() throws Exception {
            monday.cancel(BigDecimal.ZERO);
            reservations.save(monday);

            mvc.perform(listFor("booker1").param("spaceId",
                            room.getSpaceId().toString()))
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].status").value("CANCELLED"));
        }
    }

    /**
     * API tests for POST /api/reservations.
     *
     * Covers a valid booking and each kind
     * of refusal (from the original CreateReservationApiTest).
     *
     * Uses its own place, Butler Library (open 09:00 to 17:00), with
     * Room 301 (capacity 8, 30.00 an hour), booked by ApiTestBase's
     * booker1.
     */
    @Nested
    class CreateReservation {

        private Long spaceId;

        @BeforeEach
        void setUp() {
            Place place = places.save(new Place(
                    "Butler Library", "America/New_York",
                    LocalTime.of(9, 0), LocalTime.of(17, 0), 24, 50));
            Space space = spaces.save(new Space(
                    place, "Room 301", 8, new BigDecimal("30.00"), Set.of()));
            spaceId = space.getSpaceId();
        }

        private String body(final String start, final String end,
                            final int groupSize) {
            return """
                {
                  "bookerId": "booker1",
                  "spaceId": %d,
                  "startTime": "%s",
                  "endTime": "%s",
                  "groupSize": %d
                }
                """.formatted(spaceId, start, end, groupSize);
        }

        private ResultActions send(
                final String json) throws Exception {
            return mvc.perform(post("/api/reservations")
                    .header(CLIENT_HEADER, clientId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json));
        }

        @Test
        void createsAConfirmedReservationWithAPrice() throws Exception {
            send(body("2030-06-10T10:00:00", "2030-06-10T12:00:00", 4))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.reservationId").exists())
                    .andExpect(jsonPath("$.status").value("CONFIRMED"))
                    .andExpect(jsonPath("$.price").value(60.00))
                    .andExpect(jsonPath("$.bookerId").value("booker1"))
                    .andExpect(jsonPath("$.createdByClientId")
                            .value(clientId));
        }

        /** Invalid partition for a request with no X-Client-ID header. */
        @Test
        void rejectsARequestWithoutAClientId() throws Exception {
            mvc.perform(post("/api/reservations")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body("2030-06-10T10:00:00",
                                    "2030-06-10T12:00:00", 2)))
                    .andExpect(status().isBadRequest());
        }

        /** Invalid partition for a client ID that was never registered. */
        @Test
        void rejectsAnUnregisteredClientId() throws Exception {
            mvc.perform(post("/api/reservations")
                            .header(CLIENT_HEADER, "not-registered")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body("2030-06-10T10:00:00",
                                    "2030-06-10T12:00:00", 2)))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.detail")
                            .value("Unknown client: not-registered"));
        }

        @Test
        void rejectsAGroupLargerThanTheSpace() throws Exception {
            send(body("2030-06-10T10:00:00", "2030-06-10T12:00:00", 20))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void rejectsAWindowOutsideOperatingHours() throws Exception {
            send(body("2030-06-10T08:00:00", "2030-06-10T10:00:00", 2))
                    .andExpect(status().isUnprocessableContent());
        }

        @Test
        void rejectsEndBeforeStart() throws Exception {
            send(body("2030-06-10T12:00:00", "2030-06-10T10:00:00", 2))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void rejectsAnOverlappingReservation() throws Exception {
            send(body("2030-06-10T10:00:00", "2030-06-10T12:00:00", 2))
                    .andExpect(status().isCreated());

            send(body("2030-06-10T11:00:00", "2030-06-10T13:00:00", 2))
                    .andExpect(status().isConflict());
        }

        @Test
        void rejectsAnUnknownSpace() throws Exception {
            send("""
                {
                  "bookerId": "booker1",
                  "spaceId": 999999,
                  "startTime": "2030-06-10T10:00:00",
                  "endTime": "2030-06-10T12:00:00",
                  "groupSize": 2
                }
                """).andExpect(status().isNotFound());
        }

        @Test
        void rejectsAWindowInThePast() throws Exception {
            send(body("2020-06-10T10:00:00", "2020-06-10T12:00:00", 2))
                    .andExpect(status().isUnprocessableContent());
        }
    }

    /**
     * API tests for POST /api/reservations equivalence partitions.
     *
     * Room A has capacity 6; the place is open 08:00 to 20:00.
     */
    @Nested
    class CreateReservationBoundaries {

        /** One invalid field per case; SPACE is replaced with Room A's id. */
        static Stream<Arguments> invalidBodies() {
            String start = "\"startTime\": \"2030-06-03T10:00\"";
            String end = "\"endTime\": \"2030-06-03T12:00\"";
            return Stream.of(
                    Arguments.of("missing bookerId",
                            "{\"spaceId\": SPACE, " + start + ", " + end + ", \"groupSize\": 2}"),
                    Arguments.of("blank bookerId",
                            "{\"bookerId\": \" \", \"spaceId\": SPACE, " + start + ", " + end + ", \"groupSize\": 2}"),
                    Arguments.of("missing spaceId",
                            "{\"bookerId\": \"booker1\", " + start + ", " + end + ", \"groupSize\": 2}"),
                    Arguments.of("missing startTime",
                            "{\"bookerId\": \"booker1\", \"spaceId\": SPACE, " + end + ", \"groupSize\": 2}"),
                    Arguments.of("missing endTime",
                            "{\"bookerId\": \"booker1\", \"spaceId\": SPACE, " + start + ", \"groupSize\": 2}"),
                    Arguments.of("groupSize 0",
                            "{\"bookerId\": \"booker1\", \"spaceId\": SPACE, " + start + ", " + end + ", \"groupSize\": 0}"),
                    Arguments.of("groupSize -1",
                            "{\"bookerId\": \"booker1\", \"spaceId\": SPACE, " + start + ", " + end + ", \"groupSize\": -1}"),
                    Arguments.of("missing groupSize",
                            "{\"bookerId\": \"booker1\", \"spaceId\": SPACE, " + start + ", " + end + "}"));
        }

        /** Invalid partitions for missing inputs for bookerId, spaceId,
         *  startTime / endTime, and groupSize, also invalid partitions
         *  for groupSize > 0.
         */
        @ParameterizedTest(name = "{0}")
        @MethodSource("invalidBodies")
        void rejectsEachInvalidField(final String label, final String json)
                throws Exception {
            postJson("/api/reservations",
                    json.replace("SPACE", room.getSpaceId().toString()))
                    .andExpect(status().isBadRequest());
        }

        /** Invalid partition for bookerId that does not exist in database. */
        @Test
        void rejectsAnUnknownBooker() throws Exception {
            book("nobody", room.getSpaceId(), at("10:00"), at("12:00"), 2)
                    .andExpect(status().isNotFound());
        }

        /** Invalid boundary partition for booking end time being equal to start time. */
        @Test
        void rejectsEndEqualToStart() throws Exception {
            book("booker1", room.getSpaceId(), at("10:00"), at("10:00"), 2)
                    .andExpect(status().isBadRequest());
        }

        /** Valid boundary partition for groupSize >= 1. */
        @Test
        void acceptsAGroupOfOne() throws Exception {
            book("booker1", room.getSpaceId(), at("10:00"), at("12:00"), 1)
                    .andExpect(status().isCreated());
        }

        /** Valid boundary partition where groupSize equals room capacity. */
        @Test // E8-16
        void acceptsAGroupEqualToCapacity() throws Exception {
            book("booker1", room.getSpaceId(), at("10:00"), at("12:00"), 6)
                    .andExpect(status().isCreated());
        }

        /** Valid boundary partition for reservation startTime equals place opening time,
         *  and valid boundary partition for reservation endTme equals place closing time.
         *
         */
        @Test
        void acceptsAWindowAtOpeningAndClosing() throws Exception {
            book("booker1", room.getSpaceId(), at("08:00"), at("20:00"), 2)
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.price").value(240.0));
        }

        /** Invalid boundary partition for reservation startTime sooner than place
         *  opening time and endTime later than place closing time.
         */
        @ParameterizedTest(name = "{0} to {1}")
        @CsvSource({"07:59, 09:00", "19:00, 20:01"})
        void rejectsOneMinuteOutsideHours(final String start, final String end)
                throws Exception {
            book("booker1", room.getSpaceId(), at(start), at(end), 2)
                    .andExpect(status().isUnprocessableContent());
        }

        /** Invalid partition for booking start and end time to be on different days. */
        @Test
        void rejectsAWindowSpanningTwoDays() throws Exception {
            book("booker1", room.getSpaceId(), at("19:00"),
                    at("09:00").plusDays(1), 2)
                    .andExpect(status().isUnprocessableContent());
        }

        /** Valid boundary partition for a booking that starts at another's end time. */
        @Test
        void acceptsABookingThatStartsWhenAnotherEnds() throws Exception {
            saveReservation(booker2, room, at("10:00"), at("12:00"));

            book("booker1", room.getSpaceId(), at("12:00"), at("13:00"), 2)
                    .andExpect(status().isCreated());
        }

        /** Valid partition for booking that only overlaps with a canceled reservation. */
        @Test
        void acceptsASlotFreedByACancellation() throws Exception {
            Reservation cancelled =
                    saveReservation(booker2, room, at("10:00"), at("12:00"));
            cancelled.cancel(BigDecimal.ZERO);
            reservations.save(cancelled);

            book("booker1", room.getSpaceId(), at("10:00"), at("12:00"), 2)
                    .andExpect(status().isCreated());
        }

        /** Invalid partition for API request body using incorrect JSON format. */
        @Test // E8-27
        void rejectsMalformedJson() throws Exception {
            postJson("/api/reservations", "{\"bookerId\": ")
                    .andExpect(status().isBadRequest());
        }

        /** Invalid partition for API request body using non-JSON format. */
        @Test // E8-27
        void rejectsNonJson() throws Exception {
            mvc.perform(post("/api/reservations")
                            .header(CLIENT_HEADER, clientId)
                            .contentType(MediaType.TEXT_PLAIN).content("book it"))
                    .andExpect(status().isUnsupportedMediaType());
        }
    }

    /**
     * API tests for PATCH /api/reservations/{id}.
     *
     * Covers changing fields, keeping omitted ones, and each kind of refusal.
     *
     * Uses its own place, Butler Library (open 09:00 to 17:00), with
     * Room 301 (capacity 8, 30.00 an hour) and booker1's 10:00 to 14:00
     * booking on 10 June 2030, priced 120.00.
     */
    @Nested
    class ModifyReservation {

        /**
         * A date far enough ahead that the reservation has not passed.
         * Named so it isn't confused with ApiTestBase's DAY (3 June).
         */
        private static final LocalDateTime JUNE_10 =
                LocalDateTime.of(2030, 6, 10, 0, 0);

        private Space space;
        private Booker booker;
        private Long reservationId;

        @BeforeEach
        void setUp() {
            Place place = places.save(new Place(
                    "Butler Library", "America/New_York",
                    LocalTime.of(9, 0), LocalTime.of(17, 0), 24, 50));
            space = spaces.save(new Space(
                    place, "Room 301", 8, new BigDecimal("30.00"), Set.of()));
            booker = booker1;

            // 10:00-14:00, 4 hours at 30.00/hr = 120.00
            reservationId = reservations.save(new Reservation(
                    booker, space, JUNE_10.withHour(10), JUNE_10.withHour(14), 4,
                    new BigDecimal("120.00"))).getReservationId();
        }

        private ResultActions send(final Long id, final String json)
                throws Exception {
            return mvc.perform(patch("/api/reservations/" + id)
                    .header(CLIENT_HEADER, clientId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json));
        }

        /** Invalid partition for a modify request with no X-Client-ID header. */
        @Test
        void rejectsARequestWithoutAClientId() throws Exception {
            mvc.perform(patch("/api/reservations/" + reservationId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"bookerId\": \"booker1\"}"))
                    .andExpect(status().isBadRequest());
        }

        /** Invalid partition for a modify request from an unregistered client. */
        @Test
        void rejectsAnUnregisteredClientId() throws Exception {
            mvc.perform(patch("/api/reservations/" + reservationId)
                            .header(CLIENT_HEADER, "not-registered")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"bookerId\": \"booker1\"}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.detail")
                            .value("Unknown client: not-registered"));
        }

        @Test
        void changesTheWindowAndRecalculatesThePrice() throws Exception {
            send(reservationId, """
                {
                  "bookerId": "booker1",
                  "startTime": "2030-06-10T10:00:00",
                  "endTime": "2030-06-10T12:00:00"
                }
                """)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.endTime")
                            .value("2030-06-10T12:00:00"))
                    .andExpect(jsonPath("$.price").value(60.00))
                    .andExpect(jsonPath("$.groupSize").value(4));
        }

        @Test
        void shrinkingItsOwnWindowDoesNotConflictWithItself() throws Exception {
            // 11:00-13:00 sits entirely inside the existing 10:00-14:00
            send(reservationId, """
                {
                  "bookerId": "booker1",
                  "startTime": "2030-06-10T11:00:00",
                  "endTime": "2030-06-10T13:00:00"
                }
                """)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.price").value(60.00));
        }

        @Test
        void keepsFieldsThatAreLeftOut() throws Exception {
            send(reservationId, """
                {"bookerId": "booker1", "groupSize": 2}
                """)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.groupSize").value(2))
                    .andExpect(jsonPath("$.startTime")
                            .value("2030-06-10T10:00:00"))
                    .andExpect(jsonPath("$.endTime")
                            .value("2030-06-10T14:00:00"))
                    .andExpect(jsonPath("$.price").value(120.00));
        }

        @Test
        void rejectsAGroupLargerThanTheSpace() throws Exception {
            send(reservationId, """
                {"bookerId": "booker1", "groupSize": 20}
                """)
                    .andExpect(status().isBadRequest());
        }

        @Test
        void rejectsAWindowOutsideOperatingHours() throws Exception {
            send(reservationId, """
                {
                  "bookerId": "booker1",
                  "startTime": "2030-06-10T08:00:00",
                  "endTime": "2030-06-10T10:00:00"
                }
                """)
                    .andExpect(status().isUnprocessableContent());
        }

        @Test
        void rejectsOverlapWithAnotherReservation() throws Exception {
            reservations.save(new Reservation(
                    booker, space, JUNE_10.withHour(15), JUNE_10.withHour(16), 2,
                    new BigDecimal("30.00")));

            send(reservationId, """
                {
                  "bookerId": "booker1",
                  "startTime": "2030-06-10T14:00:00",
                  "endTime": "2030-06-10T16:00:00"
                }
                """)
                    .andExpect(status().isConflict());
        }

        @Test
        void rejectsACancelledReservation() throws Exception {
            reservations.findById(reservationId).orElseThrow()
                    .setStatus(ReservationStatus.CANCELLED);
            reservations.flush();

            send(reservationId, """
                {"bookerId": "booker1", "groupSize": 2}
                """)
                    .andExpect(status().isConflict());
        }

        @Test
        void rejectsAReservationThatHasAlreadyStarted() throws Exception {
            Long past = reservations.save(new Reservation(
                    booker, space,
                    LocalDateTime.of(2020, 6, 10, 10, 0),
                    LocalDateTime.of(2020, 6, 10, 12, 0), 2,
                    new BigDecimal("60.00"))).getReservationId();

            send(past, """
                {"bookerId": "booker1", "groupSize": 3}
                """)
                    .andExpect(status().isConflict());
        }

        @Test
        void rejectsAnUnknownReservation() throws Exception {
            send(999999L, """
                {"bookerId": "booker1", "groupSize": 2}
                """)
                    .andExpect(status().isNotFound());
        }

        @Test
        void rejectsAModificationByAnotherBooker() throws Exception {
            send(reservationId, """
                {"bookerId": "booker2", "groupSize": 2}
                """)
                    .andExpect(status().isForbidden());
        }

        @Test
        void rejectsReschedulingIntoThePast() throws Exception {
            send(reservationId, """
                {
                  "bookerId": "booker1",
                  "startTime": "2020-06-10T10:00:00",
                  "endTime": "2020-06-10T12:00:00"
                }
                """)
                    .andExpect(status().isUnprocessableContent());
        }
    }

    /**
     * API tests for PATCH /api/reservations/{reservationId} equivalence partitions.
     *
     * booker1's booking is in Room A (capacity 6), 3 June 10:00 to
     * 12:00, for 2 people.
     */
    @Nested
    class ModifyReservationBoundaries {

        private Reservation booking;

        @BeforeEach
        void saveBooker1Booking() {
            booking = saveReservation(booker1, room, at("10:00"), at("12:00"));
        }

        private org.springframework.test.web.servlet.ResultActions modify(
                final String json) throws Exception {
            return patchJson("/api/reservations/{id}", json,
                    booking.getReservationId());
        }

        @ParameterizedTest(name = "body {0}") // E9-6
        @ValueSource(strings = {"{}", "{\"bookerId\": \"\"}"})
        void rejectsAMissingBookerId(final String json) throws Exception {
            modify(json).andExpect(status().isBadRequest());
        }

        /** Invalid partition for bookerId that does not exist in database. */
        @Test
        void rejectsAnUnknownBooker() throws Exception {
            modify("{\"bookerId\": \"nobody\", \"groupSize\": 3}")
                    .andExpect(status().isNotFound());
        }

        /** Invalid boundary partition for groupSize equals 0. */
        @Test
        void rejectsAZeroGroupSize() throws Exception {
            modify("{\"bookerId\": \"booker1\", \"groupSize\": 0}")
                    .andExpect(status().isBadRequest());
        }

        /** Valid partition for modifying reservation to a spaceId for an already existing space. */
        @Test
        void movesToAnotherSpace() throws Exception {
            Space bigger = saveSpace(place, "Room B", 8, "30.00", Set.of());

            modify("{\"bookerId\": \"booker1\", \"spaceId\": %d}"
                    .formatted(bigger.getSpaceId()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.spaceId")
                            .value(bigger.getSpaceId().intValue()))
                    .andExpect(jsonPath("$.price").value(60.0));
        }

        /** Invalid partition for modifying reservation to a spaceId that has too small capacity. */
        @Test
        void rejectsAMoveToASpaceTooSmall() throws Exception {
            Space booth = saveSpace(place, "Booth", 1, "5.00", Set.of());

            modify("{\"bookerId\": \"booker1\", \"spaceId\": %d}"
                    .formatted(booth.getSpaceId()))
                    .andExpect(status().isBadRequest());
        }

        /** Invalid partition for modifying a reservation with a spaceId that does not exist. */
        @Test
        void rejectsAnUnknownSpace() throws Exception {
            modify("{\"bookerId\": \"booker1\", \"spaceId\": 999999}")
                    .andExpect(status().isNotFound());
        }

        /** Invalid boundary partitions to modify with end time equal to start time. */
        @Test // E9-18
        void rejectsEndEqualToStart() throws Exception {
            modify("""
                    {"bookerId": "booker1", "startTime": "2030-06-03T11:00",
                     "endTime": "2030-06-03T11:00"}""")
                    .andExpect(status().isBadRequest());
        }
    }

    /**
     * API tests for E10, POST /api/reservations/{id}/cancel.
     *
     * booker1's booking is in Room A, 3 June 2030 10:00 to 12:00,
     * priced 40.00. The place refunds 50% if canceled at least 24 hours ahead.
     */
    @Nested
    class CancelReservation {

        private Reservation booking;

        @BeforeEach
        void saveBooker1Booking() {
            booking = saveReservation(booker1, room, at("10:00"), at("12:00"));
        }

        private ResultActions cancel(final Object id, final String bookerId)
                throws Exception {
            return mvc.perform(post("/api/reservations/{id}/cancel", id)
                    .header(CLIENT_HEADER, clientId)
                    .param("bookerId", bookerId));
        }

        /** A booking that starts this long from now, in the place's zone. */
        private Reservation startingIn(final Space space, final Duration ahead) {
            LocalDateTime start = LocalDateTime.now(ZoneId.of("America/New_York"))
                    .plus(ahead).truncatedTo(ChronoUnit.MINUTES);
            return saveReservation(booker1, space, start, start.plusHours(1));
        }

        /** Invalid partition for (reservation) id that does not exist in database. */
        @Test
        void rejectsAnUnknownReservation() throws Exception {
            cancel(999_999, "booker1").andExpect(status().isNotFound());
        }

        /** Invalid partition for (reservation) id of non-numeric value. */
        @Test
        void rejectsANonNumericId() throws Exception {
            cancel("abc", "booker1").andExpect(status().isBadRequest());
        }

        /** Invalid partition for bookerId that is empty or missing. */
        @Test
        void rejectsAMissingBookerId() throws Exception {
            mvc.perform(post("/api/reservations/{id}/cancel",
                            booking.getReservationId())
                            .header(CLIENT_HEADER, clientId))
                    .andExpect(status().isBadRequest());
        }

        /** Invalid partition for a cancel request with no X-Client-ID header. */
        @Test
        void rejectsARequestWithoutAClientId() throws Exception {
            mvc.perform(post("/api/reservations/{id}/cancel",
                            booking.getReservationId())
                            .param("bookerId", "booker1"))
                    .andExpect(status().isBadRequest());
        }

        /** Invalid partition for a cancel request from an unregistered client. */
        @Test
        void rejectsAnUnregisteredClientId() throws Exception {
            mvc.perform(post("/api/reservations/{id}/cancel",
                            booking.getReservationId())
                            .header(CLIENT_HEADER, "not-registered")
                            .param("bookerId", "booker1"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.detail")
                            .value("Unknown client: not-registered"));
        }

        /** Invalid partition for bookerId that belongs to a different booker. */
        @Test
        void rejectsCancellationByAnotherBooker() throws Exception {
            cancel(booking.getReservationId(), "booker2")
                    .andExpect(status().isForbidden());
        }

        /** Invalid partition for canceling a completed reservation. */
        @Test
        void rejectsACompletedReservation() throws Exception {
            booking.setStatus(ReservationStatus.COMPLETED);
            reservations.save(booking);

            cancel(booking.getReservationId(), "booker1")
                    .andExpect(status().isConflict());
        }

        /** Valid boundary partition for cancellation before 24 hour cutoff */
        @Test
        void refundsOutsideTheCutoff() throws Exception {
            Reservation soon = startingIn(room, Duration.ofHours(24).plusMinutes(2));

            cancel(soon.getReservationId(), "booker1")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.refundAmount").value(20.0))
                    .andExpect(jsonPath("$.refundExplanation",
                            containsString("50%")));
        }

        /** Valid boundary partition for cancellation after the 24 hour cutoff */
        @Test
        void noRefundInsideTheCutoff() throws Exception {
            Reservation soon =
                    startingIn(room, Duration.ofHours(24).minusMinutes(2));

            cancel(soon.getReservationId(), "booker1")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.refundAmount").value(0.0))
                    .andExpect(jsonPath("$.refundExplanation",
                            containsString("No refund")));
        }

        /** Valid boundary partition for cancellation with 0 percent refund. */
        @Test
        void refundsNothingAtZeroPercent() throws Exception {
            Place strict = savePlace("API Strict Hall", LocalTime.of(8, 0),
                    LocalTime.of(20, 0), 0);
            Reservation r = saveReservation(booker1,
                    saveSpace(strict, "Room S", 6, "20.00", Set.of()),
                    at("10:00"), at("12:00"));

            cancel(r.getReservationId(), "booker1")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.refundAmount").value(0.0));
        }

        /** Valid boundary partition for cancellation with 100 percent refund. */
        @Test // E10-12
        void refundsEverythingAtOneHundredPercent() throws Exception {
            Place generous = savePlace("API Generous Hall", LocalTime.of(8, 0),
                    LocalTime.of(20, 0), 100);
            Reservation r = saveReservation(booker1,
                    saveSpace(generous, "Room G", 6, "20.00", Set.of()),
                    at("10:00"), at("12:00"));

            cancel(r.getReservationId(), "booker1")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.refundAmount").value(40.0));
        }

        /** Valid partition for canceled reservation being bookable again. */
        @Test
        void aCancelledBookingFreesItsSlot() throws Exception {
            cancel(booking.getReservationId(), "booker1")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED"));

            mvc.perform(get("/api/reservations").param("userId", "booker1"))
                    .andExpect(jsonPath("$[0].status").value("CANCELLED"));
            book("booker2", room.getSpaceId(), at("10:00"), at("12:00"), 2)
                    .andExpect(status().isCreated());
        }
    }

    /**
     * Multiple clients and persistent data, through HTTP only.
     *
     * After the fixture is saved, every step here is an API call, and each
     * step checks that it sees what earlier requests saved.
     */
    @Nested
    class BookingLifecycle {

        @Test
        void searchBookModifyCancelSearchAgain() throws Exception {
            Integer roomId = room.getSpaceId().intValue();

            search(at("10:00"), at("12:00"))
                    .andExpect(jsonPath("$[*].request.spaceId", hasItem(roomId)));

            Long id = idFrom(book("booker1", room.getSpaceId(), at("10:00"),
                            at("12:00"), 2).andExpect(status().isCreated()),
                    "$.reservationId");
            search(at("10:00"), at("12:00"))
                    .andExpect(jsonPath("$[*].request.spaceId", not(hasItem(roomId))));

            patchJson("/api/reservations/{id}", """
                    {"bookerId": "booker1", "startTime": "2030-06-03T14:00",
                     "endTime": "2030-06-03T16:00"}""", id)
                    .andExpect(status().isOk());
            search(at("10:00"), at("12:00"))
                    .andExpect(jsonPath("$[*].request.spaceId", hasItem(roomId)));
            search(at("14:00"), at("16:00"))
                    .andExpect(jsonPath("$[*].request.spaceId", not(hasItem(roomId))));

            mvc.perform(post("/api/reservations/{id}/cancel", id)
                            .header(CLIENT_HEADER, clientId)
                            .param("bookerId", "booker1"))
                    .andExpect(status().isOk());
            search(at("14:00"), at("16:00"))
                    .andExpect(jsonPath("$[*].request.spaceId", hasItem(roomId)));
        }

        /** POST /api/reservations sent by the given client instance. */
        private ResultActions bookAs(final String client, final String booker,
                                     final LocalDateTime start,
                                     final LocalDateTime end) throws Exception {
            return mvc.perform(post("/api/reservations")
                    .header(CLIENT_HEADER, client)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                            {"bookerId": "%s", "spaceId": %d,
                             "startTime": "%s", "endTime": "%s", "groupSize": 2}
                            """.formatted(booker, room.getSpaceId(), start, end)));
        }

        /**
         * Two registered client instances share one service: each request is
         * recorded against the instance that sent it, and each instance sees
         * the data the other one saved.
         */
        @Test
        void twoClientInstancesAreToldApartButShareData() throws Exception {
            String clientA = clientId;
            String clientB = registerAnotherClient("API Test Client B");
            assertNotEquals(clientA, clientB);

            Long idA = idFrom(bookAs(clientA, "booker1", at("10:00"), at("12:00"))
                            .andExpect(status().isCreated())
                            .andExpect(jsonPath("$.createdByClientId")
                                    .value(clientA)),
                    "$.reservationId");

            // B sees A's booking: an overlapping request from B is refused.
            bookAs(clientB, "booker2", at("11:00"), at("13:00"))
                    .andExpect(status().isConflict());

            // B's own booking is recorded against B, not A.
            bookAs(clientB, "booker2", at("12:00"), at("14:00"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.createdByClientId").value(clientB));

            mvc.perform(get("/api/reservations").param("userId", "booker1"))
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].reservationId")
                            .value(idA.intValue()))
                    .andExpect(jsonPath("$[0].createdByClientId")
                            .value(clientA));
            mvc.perform(get("/api/reservations").param("userId", "booker2"))
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].createdByClientId")
                            .value(clientB));

            // A booker can switch instances: booker1 cancels from client B.
            mvc.perform(post("/api/reservations/{id}/cancel", idA)
                            .header(CLIENT_HEADER, clientB)
                            .param("bookerId", "booker1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED"));
        }

        @Test
        void secondClientSeesFirstClientsBooking() throws Exception {
            book("booker1", room.getSpaceId(), at("10:00"), at("12:00"), 2)
                    .andExpect(status().isCreated());

            book("booker2", room.getSpaceId(), at("10:00"), at("12:00"), 2)
                    .andExpect(status().isConflict());
            book("booker2", room.getSpaceId(), at("11:00"), at("13:00"), 2)
                    .andExpect(status().isConflict());

            mvc.perform(get("/api/reservations").param("userId", "booker2"))
                    .andExpect(jsonPath("$", hasSize(0)));
            mvc.perform(get("/api/reservations").param("userId", "booker1"))
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].bookerId").value("booker1"));
        }
    }
}
