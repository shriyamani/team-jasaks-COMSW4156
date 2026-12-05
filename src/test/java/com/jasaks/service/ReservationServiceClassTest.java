package com.jasaks.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.jasaks.support.InMemoryRepositories.fake;
import static com.jasaks.support.InMemoryRepositories.setId;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.jasaks.dto.CancellationResponse;
import com.jasaks.dto.ReservationRequest;
import com.jasaks.dto.ReservationResponse;
import com.jasaks.dto.ReservationUpdateRequest;
import com.jasaks.model.Booker;
import com.jasaks.model.Client;
import com.jasaks.model.Place;
import com.jasaks.model.ReservationStatus;
import com.jasaks.model.Space;
import com.jasaks.repository.BookerRepository;
import com.jasaks.repository.ClientRepository;
import com.jasaks.repository.ReservationRepository;
import com.jasaks.repository.SpaceRepository;
import com.jasaks.support.InMemoryRepositories.Bookers;
import com.jasaks.support.InMemoryRepositories.Clients;
import com.jasaks.support.InMemoryRepositories.Reservations;
import com.jasaks.support.InMemoryRepositories.Spaces;

/**
 * Class test for ReservationService.
 *
 * This class runs the real service against in-memory repositories that
 * keep whatever is saved and answer queries from that data. Each test
 * calls several public methods in a row and checks that later calls
 * see what earlier ones did: create, list, modify and cancel working
 * together on shared state.
 *
 * Dates are in 2030 so the service's "must be in the future" and refund
 * rules, which read the real clock, always see these bookings as far ahead.
 */
@Tag("class")
class ReservationServiceClassTest {

    private static final LocalDate DAY = LocalDate.of(2030, 6, 3);

    /** Registered client instance that every service call comes from. */
    private static final String CLIENT_ID = "class-test-client";

    private World world;

    @BeforeEach
    void freshWorld() {
        world = new World();
    }

    /**
     * One booking's whole life, step by step. The steps share one World and
     * run in order, because each step depends on the state the last one left.
     */
    @Nested
    @DisplayName("a reservation's lifecycle")
    @TestInstance(TestInstance.Lifecycle.PER_CLASS)
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class Lifecycle {

        private World w;
        private Long booker1Booking;

        @BeforeAll
        void oneWorldForAllSteps() {
            w = new World();
        }

        @Test
        @Order(1)
        void booker1BooksRoomA() {
            ReservationResponse created = w.service.createReservation(
                    new ReservationRequest("booker1", w.roomA.getSpaceId(),
                            at("10:00"), at("12:00"), 4), CLIENT_ID);

            assertNotNull(created.reservationId());
            assertEquals(ReservationStatus.CONFIRMED, created.status());
            assertEquals(new BigDecimal("40.00"), created.price());
            booker1Booking = created.reservationId();
        }

        @Test
        @Order(2)
        void theBookingShowsInBooker1ListOnly() {
            List<ReservationResponse> booker1Reservations = list("booker1");
            assertEquals(1, booker1Reservations.size());
            assertEquals(booker1Booking, booker1Reservations.get(0).reservationId());

            assertTrue(list("booker2").isEmpty());
        }

        @Test
        @Order(3)
        void booker2CannotBookAnOverlappingSlot() {
            ResponseStatusException e = assertThrows(
                    ResponseStatusException.class,
                    () -> w.service.createReservation(
                            new ReservationRequest("booker2", w.roomA.getSpaceId(),
                                    at("11:00"), at("13:00"), 2), CLIENT_ID));
            assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        }

        @Test
        @Order(4)
        void booker2CannotModifyBooker1Booking() {
            ResponseStatusException e = assertThrows(
                    ResponseStatusException.class,
                    () -> w.service.modifyReservation(booker1Booking,
                            new ReservationUpdateRequest("booker2", null,
                                    at("14:00"), at("15:00"), null), CLIENT_ID));
            assertEquals(HttpStatus.FORBIDDEN, e.getStatusCode());
        }

        @Test
        @Order(5)
        void booker1MovesTheBookingLaterAndItIsRepriced() {
            ReservationResponse moved = w.service.modifyReservation(
                    booker1Booking,
                    new ReservationUpdateRequest("booker1", null,
                            at("13:00"), at("15:30"), null), CLIENT_ID);

            assertEquals(new BigDecimal("50.00"), moved.price());
            assertEquals(4, moved.groupSize());

            ReservationResponse listed = list("booker1").get(0);
            assertEquals(at("13:00"), listed.startTime());
            assertEquals(at("15:30"), listed.endTime());
        }

        @Test
        @Order(6)
        void theOldSlotIsFreeForBooker2Now() {
            ReservationResponse booker2Booking = w.service.createReservation(
                    new ReservationRequest("booker2", w.roomA.getSpaceId(),
                            at("10:00"), at("12:00"), 2), CLIENT_ID);

            assertEquals(ReservationStatus.CONFIRMED, booker2Booking.status());
        }

        @Test
        @Order(7)
        void booker1CancelsAndGetsHalfTheNewPriceBack() {
            CancellationResponse cancelled =
                    w.service.cancelReservation(booker1Booking, "booker1", CLIENT_ID);

            assertEquals(ReservationStatus.CANCELLED, cancelled.status());
            assertEquals(new BigDecimal("25.00"), cancelled.refundAmount());
            assertTrue(cancelled.refundExplanation().contains("50%"));
            assertEquals(ReservationStatus.CANCELLED,
                    list("booker1").get(0).status());
        }

        @Test
        @Order(8)
        void aCancelledBookingCannotBeChangedOrCancelledAgain() {
            ResponseStatusException modify = assertThrows(
                    ResponseStatusException.class,
                    () -> w.service.modifyReservation(booker1Booking,
                            new ReservationUpdateRequest("booker1", null,
                                    null, null, 3), CLIENT_ID));
            assertEquals(HttpStatus.CONFLICT, modify.getStatusCode());

            ResponseStatusException cancel = assertThrows(
                    ResponseStatusException.class,
                    () -> w.service.cancelReservation(booker1Booking, "booker1", CLIENT_ID));
            assertEquals(HttpStatus.CONFLICT, cancel.getStatusCode());
        }

        @Test
        @Order(9)
        void theCancelledSlotCanBeBookedAgain() {
            ReservationResponse rebooked = w.service.createReservation(
                    new ReservationRequest("booker2", w.roomA.getSpaceId(),
                            at("13:00"), at("15:30"), 2), CLIENT_ID);

            assertEquals(ReservationStatus.CONFIRMED, rebooked.status());
            assertEquals(2, list("booker2").size());
        }

        private List<ReservationResponse> list(final String booker) {
            return w.service.listUserReservations(
                    booker, null, null, null, null);
        }
    }

    /**
     * Independent scenarios: each starts from a fresh World (see
     * freshWorld), so they can run in any order.
     */

    @Test
    void movingToAnotherSpaceRechecksThatSpacesCapacityAndPrice() {
        Long id = world.service.createReservation(
                new ReservationRequest("booker1", world.roomB.getSpaceId(),
                        at("10:00"), at("12:00"), 10), CLIENT_ID).reservationId();

        ResponseStatusException tooBig = assertThrows(
                ResponseStatusException.class,
                () -> world.service.modifyReservation(id,
                        new ReservationUpdateRequest("booker1",
                                world.roomA.getSpaceId(), null, null, null), CLIENT_ID));
        assertEquals(HttpStatus.BAD_REQUEST, tooBig.getStatusCode());

        ReservationResponse moved = world.service.modifyReservation(id,
                new ReservationUpdateRequest("booker1",
                        world.roomA.getSpaceId(), null, null, 5), CLIENT_ID);
        assertEquals(world.roomA.getSpaceId(), moved.spaceId());
        assertEquals(new BigDecimal("40.00"), moved.price());
    }

    @Test
    void aBookingOnlyConflictsWithOtherBookingsNotItself() {
        Long booker1Reservation = world.service.createReservation(
                new ReservationRequest("booker1", world.roomA.getSpaceId(),
                        at("10:00"), at("12:00"), 2), CLIENT_ID).reservationId();
        world.service.createReservation(
                new ReservationRequest("booker2", world.roomA.getSpaceId(),
                        at("12:00"), at("14:00"), 2), CLIENT_ID);

        ResponseStatusException clash = assertThrows(
                ResponseStatusException.class,
                () -> world.service.modifyReservation(booker1Reservation,
                        new ReservationUpdateRequest("booker1", null,
                                null, at("12:30"), null), CLIENT_ID));
        assertEquals(HttpStatus.CONFLICT, clash.getStatusCode());

        ReservationResponse shrunk = world.service.modifyReservation(booker1Reservation,
                new ReservationUpdateRequest("booker1", null,
                        null, at("11:00"), null), CLIENT_ID);
        assertEquals(new BigDecimal("20.00"), shrunk.price());
    }

    /**
     * Fixtures. The in-memory repositories live in
     * com.jasaks.support.InMemoryRepositories and are shared by all
     * class tests.
     */
    private static LocalDateTime at(final String time) {
        return LocalDateTime.of(DAY, LocalTime.parse(time));
    }

    /** A fresh service plus the data its repositories hold. */
    private static final class World {

        private final Space roomA;
        private final Space roomB;
        private final ReservationService service;

        World() {
            Place place = new Place("Butler Library", "America/New_York",
                    LocalTime.of(8, 0), LocalTime.of(20, 0), 24, 50);
            setId(place, "placeId", 1L);

            Spaces spaces = new Spaces();
            roomA = spaces.save(new Space(place, "Room A", 6,
                    new BigDecimal("20.00"), new HashSet<>()));
            roomB = spaces.save(new Space(place, "Room B", 12,
                    new BigDecimal("30.00"), new HashSet<>()));

            Bookers bookers = new Bookers();
            bookers.save(new Booker("booker1", "Karin Novelia"));
            bookers.save(new Booker("booker2", "Shriya Mani"));

            Clients clients = new Clients();
            clients.save(new Client(CLIENT_ID, "Class Test Client"));

            service = new ReservationService(
                    fake(ReservationRepository.class, new Reservations()),
                    fake(BookerRepository.class, bookers),
                    fake(SpaceRepository.class, spaces),
                    fake(ClientRepository.class, clients));
        }
    }
}
