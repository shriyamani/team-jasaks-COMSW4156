package com.jasaks.integration.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jasaks.dto.ReservationResponse;
import com.jasaks.dto.SpaceResponse;
import com.jasaks.model.Booker;
import com.jasaks.model.Place;
import com.jasaks.model.Reservation;
import com.jasaks.model.ReservationStatus;
import com.jasaks.model.Space;
import com.jayway.jsonpath.JsonPath;
import com.jasaks.repository.BookerRepository;
import com.jasaks.repository.PlaceRepository;
import com.jasaks.repository.ReservationRepository;
import com.jasaks.repository.SpaceRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Internal integration: how the code between the services and HTTP turns
 * results and errors into responses.
 *  -ResponseMapping: the DTO mappers + the JPA entities they read
 *  -ErrorResponses: the services + Spring MVC's error handling
 *
 * Both share one Spring context with MockMvc, on the H2 test database.
 * Every test runs in a transaction that is rolled back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Tag("integration")
class WebLayerIntegrationTest {

    private static final LocalDateTime TEN = LocalDateTime.of(2030, 6, 3, 10, 0);

    @Autowired
    private PlaceRepository places;
    @Autowired
    private SpaceRepository spaces;
    @Autowired
    private BookerRepository bookers;
    @Autowired
    private ReservationRepository reservations;

    private Place savePlace(final String name) {
        return places.save(new Place(name, "America/New_York",
                LocalTime.of(8, 0), LocalTime.of(20, 0), 24, 50));
    }

    /**
     * Integration tests for ReservationResponse.from and SpaceResponse.from and the JPA entities.
     */
    @Nested
    class ResponseMapping {

        @Autowired
        private EntityManager entityManager;

        @Test
        void mapsAReservationLoadedFromTheDatabase() {
            Space room = spaces.save(new Space(savePlace("Butler Library"),
                    "Room A", 6, new BigDecimal("20.00"), new HashSet<>()));
            Booker booker1 = bookers.save(new Booker("booker1", "Karin Novelia"));
            Long id = reservations.save(new Reservation(booker1, room, TEN,
                    TEN.plusHours(2), 4, new BigDecimal("40.00")))
                    .getReservationId();
            clearPersistenceContext();

            ReservationResponse r = ReservationResponse.from(
                    reservations.findById(id).orElseThrow());

            assertEquals(id, r.reservationId());
            assertEquals("booker1", r.bookerId());
            assertEquals(room.getSpaceId(), r.spaceId());
            assertEquals("Room A", r.spaceName());
            assertEquals(TEN, r.startTime());
            assertEquals(4, r.groupSize());
            assertEquals(new BigDecimal("40.00"), r.price());
            assertEquals(ReservationStatus.CONFIRMED, r.status());
        }

        @Test
        void mapsASpaceWithItsPlaceAndAmenities() {
            Place place = savePlace("Lerner Hall");
            Long id = spaces.save(new Space(place, "Party Space", 20,
                    new BigDecimal("100.00"),
                    new HashSet<>(Set.of("wifi", "projector")))).getSpaceId();
            clearPersistenceContext();

            SpaceResponse s =
                    SpaceResponse.from(spaces.findById(id).orElseThrow());

            assertEquals(place.getPlaceId(), s.placeId());
            assertEquals("Lerner Hall", s.placeName());
            assertEquals(Set.of("wifi", "projector"), s.amenities());
            assertEquals(new BigDecimal("100.00"), s.hourlyRate());
        }

        private void clearPersistenceContext() {
            entityManager.flush();
            entityManager.clear();
        }
    }

    /**
     * Integration tests for services and Spring MVC's error handling.
     *
     * The services signal errors by throwing ResponseStatusException.
     * There is no custom exception handler: Spring turns each exception into
     * an HTTP response, and with spring.mvc.problemdetails.enabled=true the
     * body is an RFC 9457 ProblemDetail. These tests check that every status
     * the services use comes back in that shape, carrying the service's own
     * message.
     */
    @Nested
    class ErrorResponses {

        private static final MediaType PROBLEM =
                MediaType.APPLICATION_PROBLEM_JSON;

        /** Header that identifies the calling client instance. */
        private static final String CLIENT_HEADER = "X-Client-ID";

        @Autowired
        private MockMvc mvc;

        private Space room;
        private Reservation booking;
        private String clientId;

        @BeforeEach
        void setUp() throws Exception {
            clientId = JsonPath.read(mvc.perform(post("/api/clients")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\": \"Web Layer Client\"}"))
                    .andReturn().getResponse().getContentAsString(),
                    "$.clientId");
            room = spaces.save(new Space(savePlace("Butler Library"),
                    "Room A", 6, new BigDecimal("20.00"), new HashSet<>()));
            Booker booker1 = bookers.save(new Booker("booker1", "Karin Novelia"));
            bookers.save(new Booker("booker2", "Shriya Mani"));
            booking = reservations.save(new Reservation(booker1, room, TEN,
                    TEN.plusHours(2), 2, new BigDecimal("40.00")));
        }

        @Test
        void badRequest() throws Exception {
            mvc.perform(post("/api/reservations")
                            .header(CLIENT_HEADER, clientId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"bookerId": "booker1", "spaceId": %d,
                                     "startTime": "2030-06-03T14:00:00",
                                     "endTime": "2030-06-03T13:00:00",
                                     "groupSize": 2}
                                    """.formatted(room.getSpaceId())))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(PROBLEM))
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.detail")
                            .value("endTime must be after startTime"));
        }

        @Test
        void forbidden() throws Exception {
            mvc.perform(post("/api/reservations/{id}/cancel",
                            booking.getReservationId())
                            .header(CLIENT_HEADER, clientId)
                            .param("bookerId", "booker2"))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith(PROBLEM))
                    .andExpect(jsonPath("$.detail")
                            .value("You cannot cancel this reservation"));
        }

        @Test
        void unauthorized() throws Exception {
            mvc.perform(post("/api/reservations/{id}/cancel",
                            booking.getReservationId())
                            .header(CLIENT_HEADER, "not-registered")
                            .param("bookerId", "booker1"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().contentTypeCompatibleWith(PROBLEM))
                    .andExpect(jsonPath("$.detail")
                            .value("Unknown client: not-registered"));
        }

        @Test
        void notFound() throws Exception {
            mvc.perform(get("/api/spaces/{id}", 999_999))
                    .andExpect(status().isNotFound())
                    .andExpect(content().contentTypeCompatibleWith(PROBLEM))
                    .andExpect(jsonPath("$.detail")
                            .value("Space not found: 999999"));
        }

        @Test
        void conflict() throws Exception {
            mvc.perform(delete("/api/spaces/{id}", room.getSpaceId()))
                    .andExpect(status().isConflict())
                    .andExpect(content().contentTypeCompatibleWith(PROBLEM))
                    .andExpect(jsonPath("$.detail").value("Space "
                            + room.getSpaceId()
                            + " has reservations and cannot be deleted"));
        }

        @Test
        void unprocessable() throws Exception {
            mvc.perform(get("/api/spaces/search")
                            .param("placeName", "Butler Library")
                            .param("startTime", "2030-06-03T06:00:00")
                            .param("endTime", "2030-06-03T07:00:00")
                            .param("minCapacity", "1"))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(content().contentTypeCompatibleWith(PROBLEM))
                    .andExpect(jsonPath("$.status").value(422));
        }

        @Test
        void validationFailureIsAProblemToo() throws Exception {
            mvc.perform(post("/api/reservations")
                            .header(CLIENT_HEADER, clientId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"bookerId\": \"\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(PROBLEM));
        }

        @Test
        void malformedJsonIsABadRequestNotAServerError() throws Exception {
            mvc.perform(post("/api/reservations")
                            .header(CLIENT_HEADER, clientId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{not json"))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(PROBLEM));
        }
    }
}
