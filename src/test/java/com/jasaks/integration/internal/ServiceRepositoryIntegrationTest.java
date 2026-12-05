package com.jasaks.integration.internal;

import com.jasaks.dto.BookerRequest;
import com.jasaks.dto.ClientRequest;
import com.jasaks.dto.ClientResponse;
import com.jasaks.dto.ReservationRequest;
import com.jasaks.dto.ReservationResponse;
import com.jasaks.dto.ReservationUpdateRequest;
import com.jasaks.dto.SpaceMetrics;
import com.jasaks.dto.SpaceReportResponse;
import com.jasaks.dto.SpaceRequest;
import com.jasaks.dto.SpaceResponse;
import com.jasaks.dto.SpaceSearchRequest;
import com.jasaks.dto.SpaceSearchResponse;
import com.jasaks.model.Booker;
import com.jasaks.model.Client;
import com.jasaks.model.Place;
import com.jasaks.model.Reservation;
import com.jasaks.model.ReservationStatus;
import com.jasaks.model.Space;
import com.jasaks.repository.BookerRepository;
import com.jasaks.repository.ClientRepository;
import com.jasaks.repository.PlaceRepository;
import com.jasaks.repository.ReservationRepository;
import com.jasaks.repository.SpaceRepository;
import com.jasaks.service.BookerService;
import com.jasaks.service.ClientService;
import com.jasaks.service.ReportService;
import com.jasaks.service.ReservationService;
import com.jasaks.service.SpaceService;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Internal integration: each service + the real repositories it calls, as
 * Spring beans on the H2 test database.
 *
 * The class tests run the services against in-memory stand-ins for the
 * repositories. These tests run the same rules through the real repositories
 * and their JPQL, so they fail if the service and the real queries disagree,
 *
 * One nested class per service. They share one Spring context and the
 * repository beans below; each has its own data, saved in its own
 * @BeforeEach. Every test runs in a transaction that is rolled back.
 */
@SpringBootTest
@Transactional
@Tag("integration")
class ServiceRepositoryIntegrationTest {

    /** Monday 3 June 2030, 00:00. Far enough ahead to be bookable. */
    private static final LocalDateTime DAY = LocalDateTime.of(2030, 6, 3, 0, 0);
    private static final LocalDateTime TEN = DAY.withHour(10);
    private static final LocalDateTime NOON = DAY.withHour(12);
    /** Registered client instance that every reservation call comes from. */
    private static final String CLIENT_ID = "integration-client";

    @Autowired
    private PlaceRepository places;
    @Autowired
    private SpaceRepository spaces;
    @Autowired
    private ReservationRepository reservations;
    @Autowired
    private BookerRepository bookers;

    private Place savePlace(final LocalTime close) {
        return places.save(new Place("Butler Library", "America/New_York",
                LocalTime.of(8, 0), close, 24, 50));
    }

    private Space saveSpace(final Place place, final String name,
                            final int capacity) {
        return spaces.save(new Space(place, name, capacity,
                new BigDecimal("20.00"), new HashSet<>()));
    }

    /**
     * Integration tests for ReservationService and
     * ReservationRepository and BookerRepository and SpaceRepository.
     */
    @Nested
    class ReservationServiceWithRepositories {

        @Autowired
        private ReservationService service;
        @Autowired
        private ClientRepository clientRepository;

        private Space room;

        @BeforeEach
        void setUp() {
            room = saveSpace(savePlace(LocalTime.of(20, 0)), "Room A", 6);
            bookers.save(new Booker("booker1", "Karin Novelia"));
            bookers.save(new Booker("booker2", "Shriya Mani"));
            clientRepository.save(new Client(CLIENT_ID, "Integration Client"));
        }

        @Test
        void aCreatedReservationIsSavedWithItsPriceAndCreationTime() {
            ReservationResponse created = service.createReservation(
                    new ReservationRequest("booker1", room.getSpaceId(), TEN,
                            NOON, 4), CLIENT_ID);

            Reservation saved =
                    reservations.findById(created.reservationId()).orElseThrow();
            assertEquals(new BigDecimal("40.00"), saved.getPrice());
            assertEquals(ReservationStatus.CONFIRMED, saved.getStatus());
            assertNotNull(saved.getCreatedAt());
        }

        @Test
        void aCancelledReservationDoesNotBlockANewBooking() {
            Long id = service.createReservation(new ReservationRequest(
                    "booker1", room.getSpaceId(), TEN, NOON, 4), CLIENT_ID).reservationId();
            service.cancelReservation(id, "booker1", CLIENT_ID);

            ReservationResponse rebooked = service.createReservation(
                    new ReservationRequest("booker2", room.getSpaceId(), TEN,
                            NOON, 2), CLIENT_ID);

            assertEquals(ReservationStatus.CONFIRMED, rebooked.status());
        }

        @Test
        void anActiveReservationBlocksAnOverlappingOne() {
            service.createReservation(new ReservationRequest(
                    "booker1", room.getSpaceId(), TEN, NOON, 4), CLIENT_ID);

            ResponseStatusException e = assertThrows(
                    ResponseStatusException.class,
                    () -> service.createReservation(new ReservationRequest(
                            "booker2", room.getSpaceId(), TEN.plusHours(1),
                            NOON.plusHours(1), 2), CLIENT_ID));
            assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        }

        @Test
        void modifyDoesNotConflictWithItself() {
            Long id = service.createReservation(new ReservationRequest(
                    "booker1", room.getSpaceId(), TEN, NOON, 4), CLIENT_ID).reservationId();

            ReservationResponse moved = service.modifyReservation(id,
                    new ReservationUpdateRequest("booker1", null,
                            TEN.plusMinutes(30), NOON, null), CLIENT_ID);

            assertEquals(new BigDecimal("30.00"), moved.price());
            assertEquals(new BigDecimal("30.00"),
                    reservations.findById(id).orElseThrow().getPrice());
        }

        @Test
        void anUnknownBookerIsRejectedByTheRealLookup() {
            ResponseStatusException e = assertThrows(
                    ResponseStatusException.class,
                    () -> service.createReservation(new ReservationRequest(
                            "nobody", room.getSpaceId(), TEN, NOON, 1), CLIENT_ID));
            assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
        }
    }

    /**
     * Integration tests for SpaceService and
     * SpaceRepository and PlaceRepository and ReservationRepository.
     *
     * SpaceService asks ReservationRepository whether a space can be
     * deleted and whether it is free in a search. These tests save real
     * reservations and check that the service reacts to them.
     */
    @Nested
    class SpaceServiceWithRepositories {

        @Autowired
        private SpaceService service;

        private Place place;

        @BeforeEach
        void setUp() {
            place = savePlace(LocalTime.of(20, 0));
        }

        @Test
        void aSavedReservationBlocksDeletingTheSpace() {
            SpaceResponse room = create("Room A", Set.of());
            reserve(room);

            ResponseStatusException e = assertThrows(
                    ResponseStatusException.class,
                    () -> service.deleteSpace(room.spaceId()));
            assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
            assertTrue(spaces.existsById(room.spaceId()));
        }

        @Test
        void aSpaceWithoutReservationsIsDeletedFromTheDatabase() {
            SpaceResponse room = create("Room A", Set.of());

            service.deleteSpace(room.spaceId());

            assertFalse(spaces.existsById(room.spaceId()));
        }

        @Test
        void searchLeavesOutASpaceWithASavedReservation() {
            SpaceResponse booked = create("Room A", Set.of());
            SpaceResponse free = create("Room B", Set.of());
            reserve(booked);

            assertEquals(List.of(free.spaceId()), searchIds(Set.of()));
        }

        @Test
        void amenitiesSavedOnCreateAreMatchedBySearch() {
            SpaceResponse room = create("Room A", Set.of("WiFi", "Projector"));
            create("Room B", Set.of("wifi"));

            assertEquals(List.of(room.spaceId()),
                    searchIds(Set.of("projector", "WIFI")));
        }

        private SpaceResponse create(final String name,
                                     final Set<String> amenities) {
            return service.createSpace(new SpaceRequest(name, 6,
                    new BigDecimal("20.00"), amenities, place.getPlaceId()));
        }

        /** Saves a 10:00 to 12:00 booking straight through the repository. */
        private void reserve(final SpaceResponse space) {
            Booker alex = bookers.save(new Booker("booker1", "Karin Novelia"));
            reservations.save(new Reservation(alex,
                    spaces.findById(space.spaceId()).orElseThrow(), TEN, NOON,
                    2, new BigDecimal("40.00")));
        }

        private List<Long> searchIds(final Set<String> amenities) {
            return service.findAvailableSpaces(new SpaceSearchRequest(
                            place.getPlaceId(), TEN, NOON, 1, amenities))
                    .stream()
                    .map(SpaceSearchResponse::request)
                    .map(SpaceResponse::spaceId)
                    .toList();
        }
    }

    /**
     * Integration tests for ReportService and
     * PlaceRepository and SpaceRepository and ReservationRepository.
     *
     * ReportService reads spaces with findByPlacePlaceId and reservations
     * with findActiveReservationsInWindow. These tests save real rows and
     * check the report built from them.
     */
    @Nested
    class ReportServiceWithRepositories {

        @Autowired
        private ReportService service;

        private Place place;
        private Space roomA;
        private Space roomB;
        private Booker booker1;

        @BeforeEach
        void setUp() {
            // Open 08:00 to 16:00: 8 available hours per space per day.
            place = savePlace(LocalTime.of(16, 0));
            roomA = saveSpace(place, "Room A", 10);
            roomB = saveSpace(place, "Room B", 4);
            booker1 = bookers.save(new Booker("booker1", "Karin Novelia"));
        }

        @Test
        void reportsOnSavedReservations() {
            save(roomA, 9, 11, 4, "40.00");
            save(roomA, 13, 15, 6, "40.00");
            save(roomB, 10, 11, 4, "20.00");

            SpaceReportResponse report = service.generateSpaceReport(
                    place.getPlaceId(), null, DAY, DAY.plusDays(1));

            assertEquals(2, report.spaces().size());
            assertEquals(new BigDecimal("100.00"), report.totalRevenue());
            SpaceMetrics a = metricsFor(report, roomA);
            assertEquals(2, a.totalReservations());
            assertEquals(4.0, a.totalBookedHours(), 0.001);
            assertEquals(50.0, a.utilizationPercentage(), 0.001); // 4 of 8
            assertEquals("09:00", a.peakBookingHour());
        }

        @Test
        void cancelledRowsInTheDatabaseAreLeftOut() {
            save(roomA, 9, 11, 4, "40.00").cancel(BigDecimal.ZERO);
            save(roomA, 13, 14, 4, "20.00");

            SpaceMetrics a = metricsFor(service.generateSpaceReport(
                    place.getPlaceId(), roomA.getSpaceId(), DAY,
                    DAY.plusDays(1)), roomA);

            assertEquals(1, a.totalReservations());
            assertEquals(new BigDecimal("20.00"), a.totalRevenue());
        }

        private Reservation save(final Space space, final int startHour,
                                 final int endHour, final int group,
                                 final String price) {
            return reservations.save(new Reservation(booker1, space,
                    DAY.withHour(startHour), DAY.withHour(endHour), group,
                    new BigDecimal(price)));
        }

        private SpaceMetrics metricsFor(final SpaceReportResponse report,
                                        final Space space) {
            return report.spaces().stream()
                    .filter(m -> m.spaceId().equals(space.getSpaceId()))
                    .findFirst()
                    .orElseThrow();
        }
    }

    /**
     * BookerService + BookerRepository.
     *
     * <p>Booker is a {@code Persistable}: a new Booker is always inserted,
     * never merged into an existing row. These tests check that the service
     * and the real repository agree on that, so a taken id is refused and
     * the stored booker is left alone.
     */
    @Nested
    class BookerServiceWithRepositories {

        @Autowired
        private BookerService service;
        @Autowired
        private EntityManager entityManager;

        @Test
        void aRegisteredBookerIsSavedAndReadBackFromTheDatabase() {
            service.registerBooker(new BookerRequest("lee", "Lee Chen"));
            entityManager.clear();

            assertEquals("Lee Chen",
                    bookers.findById("lee").orElseThrow().getName());
            assertEquals("Lee Chen", service.getBooker("lee").name());
        }

        @Test
        void aTakenIdIsRefusedAndTheSavedBookerIsUnchanged() {
            bookers.saveAndFlush(new Booker("lee", "Lee Chen"));
            entityManager.clear();

            ResponseStatusException e = assertThrows(
                    ResponseStatusException.class,
                    () -> service.registerBooker(
                            new BookerRequest("lee", "Someone Else")));

            assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
            assertEquals("Lee Chen",
                    bookers.findById("lee").orElseThrow().getName());
        }
    }

    /**
     * ClientService + ClientRepository.
     *
     * <p>The service makes up the clientId and the entity sets createdAt.
     * These tests check that both reach the database.
     */
    @Nested
    class ClientServiceWithRepositories {

        @Autowired
        private ClientService service;
        @Autowired
        private ClientRepository clients;
        @Autowired
        private EntityManager entityManager;

        @Test
        void aRegisteredClientIsSavedWithItsGeneratedIdAndTime() {
            ClientResponse registered =
                    service.registerClient(new ClientRequest("Mobile App"));
            entityManager.flush();
            entityManager.clear();

            Client saved =
                    clients.findById(registered.clientId()).orElseThrow();
            assertEquals("Mobile App", saved.getName());
            assertNotNull(saved.getCreatedAt());
        }

        @Test
        void eachRegistrationGetsItsOwnRow() {
            long before = clients.count();

            String first = service.registerClient(
                    new ClientRequest("Web App")).clientId();
            String second = service.registerClient(
                    new ClientRequest("Web App")).clientId();

            assertNotEquals(first, second);
            assertEquals(before + 2, clients.count());
        }
    }
}
