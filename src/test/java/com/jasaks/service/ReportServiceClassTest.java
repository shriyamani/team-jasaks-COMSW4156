package com.jasaks.service;

import static com.jasaks.support.InMemoryRepositories.fake;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.jasaks.dto.SpaceMetrics;
import com.jasaks.dto.SpaceReportResponse;
import com.jasaks.model.Booker;
import com.jasaks.model.Place;
import com.jasaks.model.Reservation;
import com.jasaks.model.Space;
import com.jasaks.repository.PlaceRepository;
import com.jasaks.repository.ReservationRepository;
import com.jasaks.repository.SpaceRepository;
import com.jasaks.support.InMemoryRepositories.Places;
import com.jasaks.support.InMemoryRepositories.Reservations;
import com.jasaks.support.InMemoryRepositories.Spaces;

/**
 * Class test for {@link ReportService}.
 *
 * This class loads one realistic week into in-memory
 * repositories and checks every metric against values worked out by hand,
 * so all four helpers are exercised together on the same data.
 *
 * The week: Monday 2030-06-03 00:00 to Monday 2030-06-10 00:00 (7 days).
 * Butler Library is open 08:00 to 16:00, so each space has 7 x 8 = 56
 * available hours.
 */
@Tag("class")
class ReportServiceClassTest {

    private static final LocalDateTime WEEK_START =
            LocalDateTime.of(2030, 6, 3, 0, 0);
    private static final LocalDateTime WEEK_END = WEEK_START.plusDays(7);
    private static final double DELTA = 0.001;

    private Places places;
    private Spaces spaces;
    private Reservations reservations;
    private ReportService service;
    private Booker booker1;

    private Place butler;
    private Space roomA;
    private Space roomB;
    private Space roomC;

    @BeforeEach
    void loadTheWeek() {
        places = new Places();
        spaces = new Spaces();
        reservations = new Reservations();
        service = new ReportService(
                fake(PlaceRepository.class, places),
                fake(SpaceRepository.class, spaces),
                fake(ReservationRepository.class, reservations));
        booker1 = new Booker("karin", "Karin Novelia");

        butler = places.save(new Place("Butler Library", "America/New_York",
                LocalTime.of(8, 0), LocalTime.of(16, 0), 24, 50));
        roomA = spaces.save(space(butler, "Room A", 10));
        roomB = spaces.save(space(butler, "Room B", 4));
        roomC = spaces.save(space(butler, "Room C", 8));

        // Room A: four active bookings, 2 + 1 + 3 + 2 = 8 hours, plus one
        // cancelled booking that must not count.
        book(roomA, "2030-06-03T09:00", "2030-06-03T11:00", 4, "40.00");
        book(roomA, "2030-06-03T13:00", "2030-06-03T14:00", 6, "20.00");
        book(roomA, "2030-06-05T09:00", "2030-06-05T12:00", 5, "60.00");
        book(roomA, "2030-06-07T14:00", "2030-06-07T16:00", 5, "40.00");
        book(roomA, "2030-06-06T09:00", "2030-06-06T10:00", 8, "20.00")
                .cancel(BigDecimal.ZERO);

        // Room B: one booking that starts before the week does, so only
        // its last 2 hours (00:00 to 02:00 Monday) fall inside the window.
        book(roomB, "2030-06-02T22:00", "2030-06-03T02:00", 4, "30.00");

        // Room C: nothing booked.
    }

    @Test
    void roomAMetricsMatchTheHandWorkedValues() {
        SpaceMetrics a = metricsFor(roomA, report(null));

        assertEquals(4, a.totalReservations());
        assertEquals(8.0, a.totalBookedHours(), DELTA);
        assertEquals(2.0, a.averageDurationHours(), DELTA);
        // 8 booked / 56 available = 14.2857 %, rounded half up.
        assertEquals(14.29, a.utilizationPercentage(), DELTA);
        // Two bookings start at 09:00; Monday has two bookings.
        assertEquals("09:00", a.peakBookingHour());
        assertEquals("2030-06-03", a.peakBookingDate());
        // (4 + 6 + 5 + 5) / 4 = 5 people, half of capacity 10.
        assertEquals(5.0, a.averageGroupSize(), DELTA);
        assertEquals(50.0, a.averageCapacityUsed(), DELTA);
        assertEquals(new BigDecimal("160.00"), a.totalRevenue());
    }

    @Test
    void aBookingThatStartsBeforeTheWindowIsClippedToIt() {
        SpaceMetrics b = metricsFor(roomB, report(null));

        assertEquals(1, b.totalReservations());
        assertEquals(2.0, b.totalBookedHours(), DELTA);
        assertEquals(3.57, b.utilizationPercentage(), DELTA);
        // Peak hour and date come from the clipped start, not the real one.
        assertEquals("00:00", b.peakBookingHour());
        assertEquals("2030-06-03", b.peakBookingDate());
        assertEquals(100.0, b.averageCapacityUsed(), DELTA);
        // Documents current behavior: revenue is the full price even though
        // only half the booking is inside the window.
        assertEquals(new BigDecimal("30.00"), b.totalRevenue());
    }

    @Test
    void aSpaceWithNoBookingsReportsZerosAndNoPeak() {
        SpaceMetrics c = metricsFor(roomC, report(null));

        assertEquals(0, c.totalReservations());
        assertEquals(0.0, c.utilizationPercentage(), DELTA);
        assertEquals("N/A", c.peakBookingHour());
        assertEquals("N/A", c.peakBookingDate());
        assertEquals(BigDecimal.ZERO, c.totalRevenue());
    }

    @Test
    void thePlaceTotalIsTheSumOfItsSpaces() {
        SpaceReportResponse all = report(null);

        assertEquals(3, all.spaces().size());
        assertEquals(new BigDecimal("190.00"), all.totalRevenue());
    }

    @Test
    void aSingleSpaceReportMatchesThatSpaceInTheFullReport() {
        SpaceMetrics fromAll = metricsFor(roomA, report(null));
        SpaceReportResponse single = report(roomA.getSpaceId());

        assertEquals(1, single.spaces().size());
        assertEquals(fromAll, single.spaces().get(0));
        assertEquals(fromAll.totalRevenue(), single.totalRevenue());
    }

    @Test
    void aNewBookingChangesTheNextReport() {
        book(roomC, "2030-06-04T08:00", "2030-06-04T16:00", 8, "80.00");

        SpaceMetrics c = metricsFor(roomC, report(null));

        assertEquals(8.0, c.totalBookedHours(), DELTA);
        assertEquals("08:00", c.peakBookingHour());
        assertEquals(new BigDecimal("270.00"), report(null).totalRevenue());
    }

    @Test
    void onATieTheEarliestHourAndDateWin() {
        book(roomC, "2030-06-06T15:00", "2030-06-06T16:00", 2, "10.00");
        book(roomC, "2030-06-04T11:00", "2030-06-04T12:00", 2, "10.00");

        SpaceMetrics c = metricsFor(roomC, report(null));

        assertEquals("11:00", c.peakBookingHour());
        assertEquals("2030-06-04", c.peakBookingDate());
    }

    @Test
    void utilizationUsesEachPlacesOwnOpeningHours() {
        // Open overnight, 22:00 to 06:00, is 8 hours a day.
        Place overnight = places.save(new Place("Night Owl", "UTC",
                LocalTime.of(22, 0), LocalTime.of(6, 0), 24, 50));
        Space lounge = spaces.save(space(overnight, "Lounge", 10));
        // Open and close at the same time counts as 24 hours.
        Place allDay = places.save(new Place("Always Open", "UTC",
                LocalTime.MIDNIGHT, LocalTime.MIDNIGHT, 24, 50));
        Space hall = spaces.save(space(allDay, "Hall", 10));

        book(lounge, "2030-06-03T22:00", "2030-06-04T00:00", 2, "20.00");
        book(hall, "2030-06-03T00:00", "2030-06-03T06:00", 2, "20.00");

        LocalDateTime day = WEEK_START;
        SpaceMetrics l = service.generateSpaceReport(overnight.getPlaceId(),
                null, day, day.plusDays(1)).spaces().get(0);
        SpaceMetrics h = service.generateSpaceReport(allDay.getPlaceId(),
                null, day, day.plusDays(1)).spaces().get(0);

        assertEquals(25.0, l.utilizationPercentage(), DELTA); // 2 of 8
        assertEquals(25.0, h.utilizationPercentage(), DELTA); // 6 of 24
    }

    // ---------------------------------------------------------------- helpers

    private SpaceReportResponse report(final Long spaceId) {
        return service.generateSpaceReport(
                butler.getPlaceId(), spaceId, WEEK_START, WEEK_END);
    }

    private static SpaceMetrics metricsFor(final Space space,
                                           final SpaceReportResponse report) {
        List<SpaceMetrics> match = report.spaces().stream()
                .filter(m -> m.spaceId().equals(space.getSpaceId()))
                .toList();
        assertEquals(1, match.size());
        return match.get(0);
    }

    private static Space space(final Place place, final String name,
                               final int capacity) {
        return new Space(place, name, capacity, new BigDecimal("20.00"),
                new HashSet<>());
    }

    private Reservation book(final Space space, final String start,
                             final String end, final int groupSize,
                             final String price) {
        return reservations.save(new Reservation(booker1, space,
                LocalDateTime.parse(start), LocalDateTime.parse(end),
                groupSize, new BigDecimal(price)));
    }
}
