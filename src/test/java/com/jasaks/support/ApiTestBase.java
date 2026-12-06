package com.jasaks.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.jasaks.model.Booker;
import com.jasaks.model.Place;
import com.jasaks.model.Reservation;
import com.jasaks.model.Space;
import com.jasaks.repository.BookerRepository;
import com.jasaks.repository.PlaceRepository;
import com.jasaks.repository.ReservationRepository;
import com.jasaks.repository.SpaceRepository;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * Shared setup for the API tests.
 *
 * Starts the whole application and sends real HTTP requests through
 * MockMvc. Before each test it saves one place, one space and two bookers
 * through the repositories and registers a client through POST /api/clients;
 * after each test the transaction is rolled back. Tests then work only
 * through HTTP, and the shared request helpers send that client's ID in the
 * X-Client-ID header.
 *
 * Place names are unusual on purpose: the search endpoint looks places up
 * by name, and a name shared with leftover data would make that lookup fail.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Tag("api")
public abstract class ApiTestBase {

    /** The test day: Monday 3 June 2030, safely in the future. */
    protected static final LocalDate DAY = LocalDate.of(2030, 6, 3);

    /** Name of the fixture place, for search requests. */
    protected static final String PLACE_NAME = "API Test Hall";

    /** Header that identifies the calling client instance. */
    protected static final String CLIENT_HEADER = "X-Client-ID";

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected PlaceRepository places;
    @Autowired
    protected SpaceRepository spaces;
    @Autowired
    protected BookerRepository bookers;
    @Autowired
    protected ReservationRepository reservations;

    protected Place place;
    protected Space room;
    protected Booker booker1;
    protected Booker booker2;
    /** ID issued by POST /api/clients to this test's client. */
    protected String clientId;

    @BeforeEach
    void saveFixture() {
        place = places.save(new Place(PLACE_NAME, "America/New_York",
                LocalTime.of(8, 0), LocalTime.of(20, 0), 24, 50));
        room = saveSpace(place, "Room A", 6, "20.00", Set.of());
        booker1 = bookers.save(new Booker("booker1", "Karin Novelia"));
        booker2 = bookers.save(new Booker("booker2", "Shriya Mani"));
    }

    @BeforeEach
    void registerClient() throws Exception {
        clientId = registerAnotherClient("API Test Client");
    }

    /**
     * Registers a client instance through POST /api/clients and returns the
     * ID the service issued. Tests use it to act as a second instance.
     */
    protected String registerAnotherClient(final String name)
            throws Exception {
        return JsonPath.read(mvc.perform(post("/api/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"%s\"}".formatted(name)))
                .andReturn().getResponse().getContentAsString(),
                "$.clientId");
    }

    // ------------------------------------------------------------ data

    /** Saves a space directly, bypassing the API. */
    protected Space saveSpace(final Place at, final String name,
                              final int capacity, final String rate,
                              final Set<String> amenities) {
        return spaces.save(new Space(at, name, capacity, new BigDecimal(rate),
                new HashSet<>(amenities)));
    }

    /** Saves a place directly, bypassing the API (there is no place endpoint). */
    protected Place savePlace(final String name, final LocalTime open,
                              final LocalTime close, final int refundPercent) {
        return places.save(new Place(name, "America/New_York", open, close,
                24, refundPercent));
    }

    /** Saves a CONFIRMED reservation directly, bypassing the API's checks. */
    protected Reservation saveReservation(final Booker booker,
                                          final Space space,
                                          final LocalDateTime start,
                                          final LocalDateTime end) {
        return reservations.save(new Reservation(booker, space, start, end, 2,
                new BigDecimal("40.00")));
    }

    /** A date-time on the test day, from "HH:mm". */
    protected static LocalDateTime at(final String time) {
        return LocalDateTime.of(DAY, LocalTime.parse(time));
    }

    // ------------------------------------------------------------ requests

    protected ResultActions postJson(final String url, final String json,
                                     final Object... vars) throws Exception {
        return mvc.perform(post(url, vars).header(CLIENT_HEADER, clientId)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    protected ResultActions putJson(final String url, final String json,
                                    final Object... vars) throws Exception {
        return mvc.perform(put(url, vars).header(CLIENT_HEADER, clientId)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    protected ResultActions patchJson(final String url, final String json,
                                      final Object... vars) throws Exception {
        return mvc.perform(patch(url, vars).header(CLIENT_HEADER, clientId)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    /** POST /api/reservations with every field given. */
    protected ResultActions book(final String booker, final Long spaceId,
                                 final LocalDateTime start,
                                 final LocalDateTime end,
                                 final int groupSize) throws Exception {
        return postJson("/api/reservations", """
                {"bookerId": "%s", "spaceId": %d,
                 "startTime": "%s", "endTime": "%s", "groupSize": %d}
                """.formatted(booker, spaceId, start, end, groupSize));
    }

    /** GET /api/spaces/search at the fixture place, minimum capacity 1. */
    protected ResultActions search(final LocalDateTime start,
                                   final LocalDateTime end) throws Exception {
        return mvc.perform(get("/api/spaces/search")
                .param("placeName", PLACE_NAME)
                .param("startTime", start.toString())
                .param("endTime", end.toString())
                .param("minCapacity", "1"));
    }

    /** Reads a number field (such as an id) from a response body. */
    protected static Long idFrom(final ResultActions result, final String path)
            throws Exception {
        Number n = JsonPath.read(
                result.andReturn().getResponse().getContentAsString(), path);
        return n.longValue();
    }
}
