package com.jasaks.integration.internal;

import com.jasaks.dto.*;
import com.jasaks.model.Booker;
import com.jasaks.model.Client;
import com.jasaks.model.Place;
import com.jasaks.model.Space;
import com.jasaks.repository.BookerRepository;
import com.jasaks.repository.ClientRepository;
import com.jasaks.repository.PlaceRepository;
import com.jasaks.repository.SpaceRepository;
import com.jasaks.service.BookerService;
import com.jasaks.service.ReportService;
import com.jasaks.service.ReservationService;
import com.jasaks.service.SpaceService;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Internal integration: pairs of services that share data through
 * ReservationRepository (H2 test database).
 *
 * No service here calls another directly. They are linked only by the
 * rows one writes and the other reads, so these tests drive one service and
 * check what the other sees:
 * - SearchThenBooking: SpaceService and ReservationService
 * - BookingThenReport: ReservationService and ReportService
 *
 * Every test runs in a transaction that is rolled back.
 */
@SpringBootTest
@Transactional
@Tag("integration")
class CrossServiceFlowTest {

    /** Monday 3 June 2030, 00:00. Far enough ahead to be bookable. */
    private static final LocalDateTime DAY = LocalDateTime.of(2030, 6, 3, 0, 0);

    /** Registered client instance that every reservation call comes from. */
    private static final String CLIENT_ID = "integration-client";

    @Autowired
    private ReservationService reservationService;
    @Autowired
    private PlaceRepository places;
    @Autowired
    private BookerRepository bookers;
    @Autowired
    private ClientRepository clients;

    @BeforeEach
    void registerClient() {
        clients.save(new Client(CLIENT_ID, "Integration Client"));
    }

    private Place savePlace(final LocalTime close) {
        return places.save(new Place("Butler Library", "America/New_York",
                LocalTime.of(8, 0), close, 24, 50));
    }

    /**
     * Integration test for SpaceService and ReservationService.
     *
     * Search and booking each have their own copy of the availability and
     * price rules. These tests check that they agree: a space search says is
     * free can be booked, at the price search quoted, and once booked,
     * search stops offering it.
     */
    @Nested
    class SearchThenBooking {

        @Autowired
        private SpaceService spaceService;

        private Place place;

        @BeforeEach
        void setUp() {
            place = savePlace(LocalTime.of(20, 0));
            bookers.save(new Booker("booker1", "Karin Novelia"));
        }

        @ParameterizedTest(name = "{0} to {1} at {2} an hour")
        @CsvSource({
                "10:00, 12:00, 20.00",
                "10:00, 10:20, 10.00",
                "09:15, 11:00, 17.50",
                "08:00, 20:00, 33.33",
        })
        void aSpaceFoundBySearchCanBeBookedAtTheQuotedPrice(
                final String from, final String to, final String rate) {
            SpaceResponse room = spaceService.createSpace(new SpaceRequest(
                    "Room A", 6, new BigDecimal(rate), Set.of(),
                    place.getPlaceId()));
            LocalDateTime start = at(from);
            LocalDateTime end = at(to);

            List<SpaceSearchResponse> found = search(start, end);
            assertEquals(1, found.size());
            BigDecimal quoted = found.get(0).estPrice();

            ReservationResponse booked = reservationService.createReservation(
                    new ReservationRequest("booker1", room.spaceId(), start, end,
                            2), CLIENT_ID);

            assertEquals(quoted, booked.price());
            assertTrue(search(start, end).isEmpty());
        }

        private List<SpaceSearchResponse> search(final LocalDateTime start,
                                                 final LocalDateTime end) {
            return spaceService.findAvailableSpaces(new SpaceSearchRequest(
                    place.getPlaceId(), start, end, 1, Set.of()));
        }

        private LocalDateTime at(final String time) {
            return LocalDateTime.of(DAY.toLocalDate(), LocalTime.parse(time));
        }
    }

    /**
     * Integration test for ReservationService and ReportService.
     *
     * ReservationService writes bookings; ReportService reads them. These
     * tests book, modify and cancel through the service, then checks the
     * generated report.
     */
    @Nested
    class BookingThenReport {

        @Autowired
        private ReportService reports;
        @Autowired
        private SpaceRepository spaces;

        private Place place;
        private Space room;

        @BeforeEach
        void setUp() {
            // Open 08:00 to 16:00: 8 available hours a day.
            place = savePlace(LocalTime.of(16, 0));
            room = spaces.save(new Space(place, "Room A", 10,
                    new BigDecimal("20.00"), new HashSet<>()));
            bookers.save(new Booker("booker1", "Karin Novelia"));
            bookers.save(new Booker("booker2", "Shriya Mani"));
        }

        @Test
        void theReportReflectsBookingsMadeThroughTheService() {
            book("booker1", 9, 11, 4);   // 2 h, 40.00
            book("booker2", 13, 14, 6);   // 1 h, 20.00

            SpaceMetrics m = metrics();

            assertEquals(2, m.totalReservations());
            assertEquals(3.0, m.totalBookedHours(), 0.001);
            assertEquals(new BigDecimal("60.00"), m.totalRevenue());
        }

        @Test
        void aModifiedBookingIsReportedWithItsNewWindowAndPrice() {
            Long id = book("booker1", 9, 10, 4);

            reservationService.modifyReservation(id,
                    new ReservationUpdateRequest("booker1", null, null,
                            DAY.withHour(12), null), CLIENT_ID);

            SpaceMetrics m = metrics();
            assertEquals(3.0, m.totalBookedHours(), 0.001);
            assertEquals(new BigDecimal("60.00"), m.totalRevenue());
        }

        @Test
        void aCancelledBookingDropsOutOfTheReport() {
            Long id = book("booker1", 9, 11, 4);
            book("booker2", 13, 14, 6);

            reservationService.cancelReservation(id, "booker1", CLIENT_ID);

            SpaceMetrics m = metrics();
            assertEquals(1, m.totalReservations());
            assertEquals(new BigDecimal("20.00"), m.totalRevenue());
            assertEquals("13:00", m.peakBookingHour());
        }

        private Long book(final String booker, final int from, final int to,
                          final int group) {
            return reservationService.createReservation(new ReservationRequest(
                    booker, room.getSpaceId(), DAY.withHour(from),
                    DAY.withHour(to), group), CLIENT_ID).reservationId();
        }

        private SpaceMetrics metrics() {
            SpaceReportResponse report = reports.generateSpaceReport(
                    place.getPlaceId(), room.getSpaceId(), DAY,
                    DAY.plusDays(1));
            return report.spaces().get(0);
        }
    }

    /**
     * Integration test for BookerService and ReservationService.
     *
     * BookerService writes bookers; ReservationService looks them up
     * before every booking. These tests register through one service and
     * book through the other.
     */
    @Nested
    class RegisterThenBook {

        @Autowired
        private BookerService bookerService;
        @Autowired
        private SpaceRepository spaces;

        private Space room;

        @BeforeEach
        void setUp() {
            room = spaces.save(new Space(savePlace(LocalTime.of(20, 0)),
                    "Room A", 6, new BigDecimal("20.00"), new HashSet<>()));
        }

        @Test
        void anUnregisteredBookerCanBookOnceRegistered() {
            ReservationRequest request = new ReservationRequest("janice",
                    room.getSpaceId(), DAY.withHour(10), DAY.withHour(12), 2);

            ResponseStatusException e = assertThrows(
                    ResponseStatusException.class,
                    () -> reservationService.createReservation(request, CLIENT_ID));
            assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());

            bookerService.registerBooker(new BookerRequest("janice", "Janice Wong"));

            ReservationResponse booked =
                    reservationService.createReservation(request, CLIENT_ID);
            assertEquals("janice", booked.bookerId());
        }

        @Test
        void eachRegisteredBookerSeesOnlyTheirOwnReservations() {
            bookerService.registerBooker(new BookerRequest("janice", "Janice Wong"));
            bookerService.registerBooker(new BookerRequest("annie", "Annie Wang"));
            reservationService.createReservation(new ReservationRequest("janice",
                    room.getSpaceId(), DAY.withHour(10), DAY.withHour(12), 2), CLIENT_ID);

            assertEquals(1, reservationService.listUserReservations(
                    "janice", null, null, null, null).size());
            assertEquals(0, reservationService.listUserReservations(
                    "annie", null, null, null, null).size());
        }
    }
}
