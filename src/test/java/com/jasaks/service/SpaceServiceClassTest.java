package com.jasaks.service;

import static com.jasaks.support.InMemoryRepositories.fake;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.jasaks.dto.SpaceRequest;
import com.jasaks.dto.SpaceResponse;
import com.jasaks.dto.SpaceSearchRequest;
import com.jasaks.dto.SpaceSearchResponse;
import com.jasaks.model.Booker;
import com.jasaks.model.Place;
import com.jasaks.model.Reservation;
import com.jasaks.repository.PlaceRepository;
import com.jasaks.repository.ReservationRepository;
import com.jasaks.repository.SpaceRepository;
import com.jasaks.support.InMemoryRepositories.Places;
import com.jasaks.support.InMemoryRepositories.Reservations;
import com.jasaks.support.InMemoryRepositories.Spaces;

/**
 * Class test for SpaceService.
 *
 * Runs the real service against in-memory repositories, so spaces created
 * or updated by one call are what later calls list, search and delete.
 * Each test is a short scenario across several public methods; a fresh set
 * of repositories is built before each test, so the tests run in any order.
 *
 * Dates are in 2030 and inside the place's hours (08:00 to 20:00).
 */
@Tag("class")
class SpaceServiceClassTest {

    private static final LocalDate DAY = LocalDate.of(2030, 6, 3);

    private Places places;
    private Spaces spaces;
    private Reservations reservations;
    private SpaceService service;
    private Place butler;
    private Place lerner;

    @BeforeEach
    void setUp() {
        places = new Places();
        spaces = new Spaces();
        reservations = new Reservations();
        service = new SpaceService(
                fake(SpaceRepository.class, spaces),
                fake(PlaceRepository.class, places),
                fake(ReservationRepository.class, reservations));

        butler = places.save(new Place("Butler Library", "America/New_York",
                LocalTime.of(8, 0), LocalTime.of(20, 0), 24, 50));
        lerner = places.save(new Place("Lerner Hall", "America/New_York",
                LocalTime.of(8, 0), LocalTime.of(20, 0), 24, 50));
    }

    @Test
    void aCreatedSpaceCanBeReadListedAndFoundBySearch() {
        SpaceResponse created = service.createSpace(request(
                "Room A", 6, "20.00", Set.of("WiFi"), butler));

        assertEquals("Room A", service.getSpace(created.spaceId()).spaceName());
        assertEquals(List.of(created.spaceId()),
                ids(service.getSpaces(butler.getPlaceId())));

        List<SpaceSearchResponse> found = search(butler, "10:00", "12:00",
                4, Set.of("wifi"));
        assertEquals(1, found.size());
        assertEquals(created.spaceId(), found.get(0).request().spaceId());
        assertEquals(new BigDecimal("40.00"), found.get(0).estPrice());
    }

    @Test
    void searchUsesTheValuesFromTheLatestUpdate() {
        SpaceResponse room = service.createSpace(request(
                "Room A", 10, "20.00", Set.of(), butler));
        assertEquals(1, search(butler, "10:00", "11:00", 8, Set.of()).size());

        service.updateSpace(room.spaceId(), request(
                "Room A", 6, "30.00", Set.of("projector"), butler));

        assertTrue(search(butler, "10:00", "11:00", 8, Set.of()).isEmpty());
        List<SpaceSearchResponse> withProjector =
                search(butler, "10:00", "11:00", 6, Set.of("projector"));
        assertEquals(1, withProjector.size());
        assertEquals(new BigDecimal("30.00"), withProjector.get(0).estPrice());
    }

    @Test
    void movingASpaceToAnotherPlaceChangesWhereItIsListedAndFound() {
        SpaceResponse room = service.createSpace(request(
                "Room A", 6, "20.00", Set.of(), butler));

        service.updateSpace(room.spaceId(), request(
                "Room A", 6, "20.00", Set.of(), lerner));

        assertTrue(service.getSpaces(butler.getPlaceId()).isEmpty());
        assertEquals(List.of(room.spaceId()),
                ids(service.getSpaces(lerner.getPlaceId())));
        assertTrue(search(butler, "10:00", "11:00", 1, Set.of()).isEmpty());
        assertEquals(1, search(lerner, "10:00", "11:00", 1, Set.of()).size());
    }

    @Test
    void aBookingHidesTheSpaceFromSearchAndBlocksDeletion() {
        SpaceResponse roomA = service.createSpace(request(
                "Room A", 6, "20.00", Set.of(), butler));
        SpaceResponse roomB = service.createSpace(request(
                "Room B", 6, "20.00", Set.of(), butler));
        book(roomA, "10:00", "12:00");

        assertEquals(List.of(roomB.spaceId()), searchIds("10:00", "12:00"));
        assertEquals(List.of(roomB.spaceId()), searchIds("11:00", "13:00"));
        // Touching the end of the booking is not an overlap.
        assertEquals(List.of(roomA.spaceId(), roomB.spaceId()),
                searchIds("12:00", "13:00"));

        ResponseStatusException e = assertThrows(
                ResponseStatusException.class,
                () -> service.deleteSpace(roomA.spaceId()));
        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        assertEquals(2, service.getSpaces(butler.getPlaceId()).size());
    }

    /*
     * Documents current behavior: a cancelled booking frees the slot for
     * search, but deleteSpace still refuses, because existsBySpaceSpaceId
     * counts reservations of any status. Change this test if you decide a
     * space with only cancelled bookings should be deletable.
     */
    @Test
    void aCancelledBookingFreesTheSlotButStillBlocksDeletion() {
        SpaceResponse roomA = service.createSpace(request(
                "Room A", 6, "20.00", Set.of(), butler));
        book(roomA, "10:00", "12:00").cancel(BigDecimal.ZERO);

        assertEquals(List.of(roomA.spaceId()), searchIds("10:00", "12:00"));
        assertThrows(ResponseStatusException.class,
                () -> service.deleteSpace(roomA.spaceId()));
    }

    @Test
    void aDeletedSpaceIsGoneFromEveryRead() {
        SpaceResponse roomA = service.createSpace(request(
                "Room A", 6, "20.00", Set.of(), butler));

        service.deleteSpace(roomA.spaceId());

        ResponseStatusException e = assertThrows(
                ResponseStatusException.class,
                () -> service.getSpace(roomA.spaceId()));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
        assertTrue(service.getSpaces(null).isEmpty());
        assertTrue(searchIds("10:00", "12:00").isEmpty());
        assertThrows(ResponseStatusException.class,
                () -> service.updateSpace(roomA.spaceId(), request(
                        "Room A", 6, "20.00", Set.of(), butler)));
    }

    @Test
    void searchByPlaceNameFindsThePlaceTheSpacesWereCreatedIn() {
        service.createSpace(request("Room A", 6, "20.00", Set.of(), lerner));

        Long placeId = service.findPlaceIdByName("Lerner Hall");

        assertEquals(lerner.getPlaceId(), placeId);
        assertEquals(1, search(lerner, "09:00", "10:00", 1, Set.of()).size());
    }

    // ---------------------------------------------------------------- helpers

    private static SpaceRequest request(final String name, final int capacity,
                                        final String rate,
                                        final Set<String> amenities,
                                        final Place place) {
        return new SpaceRequest(name, capacity, new BigDecimal(rate),
                amenities, place.getPlaceId());
    }

    private List<SpaceSearchResponse> search(final Place place,
                                             final String from,
                                             final String to,
                                             final int minCapacity,
                                             final Set<String> amenities) {
        return service.findAvailableSpaces(new SpaceSearchRequest(
                place.getPlaceId(), at(from), at(to), minCapacity, amenities));
    }

    private List<Long> searchIds(final String from, final String to) {
        return search(butler, from, to, 1, Set.of()).stream()
                .map(r -> r.request().spaceId())
                .toList();
    }

    private Reservation book(final SpaceResponse space, final String from,
                             final String to) {
        return reservations.save(new Reservation(
                new Booker("alex", "Alex Lee"),
                spaces.findById(space.spaceId()).orElseThrow(),
                at(from), at(to), 2, new BigDecimal("40.00")));
    }

    private static List<Long> ids(final List<SpaceResponse> list) {
        return list.stream().map(SpaceResponse::spaceId).toList();
    }

    private static LocalDateTime at(final String time) {
        return LocalDateTime.of(DAY, LocalTime.parse(time));
    }
}
