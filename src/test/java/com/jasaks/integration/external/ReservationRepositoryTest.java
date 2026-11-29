package com.jasaks.integration.external;

import com.jasaks.model.Booker;
import com.jasaks.model.Place;
import com.jasaks.model.Reservation;
import com.jasaks.model.ReservationStatus;
import com.jasaks.model.Space;
import com.jasaks.repository.BookerRepository;
import com.jasaks.repository.PlaceRepository;
import com.jasaks.repository.ReservationRepository;
import com.jasaks.repository.SpaceRepository;
import com.jasaks.support.PostgresContainerConfig;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * External integration test: ReservationRepository with JPA/Hibernate
 * and a real PostgreSQL database (Testcontainers). Needs Docker running.
 *
 * Checks how our code uses the database: the handwritten @Query
 * methods, the derived queries the services rely on
 * findByBookerBookerId, existsBySpaceSpaceId, and how the
 * Reservation entity's columns are stored and read back.
 *
 * The in-memory Reservations class in
 * support/InMemoryRepositories copies these query rules for the
 * class tests. If a query here changes, change that copy too.
 *
 * Each test runs in a transaction that is rolled back afterwards, so
 * no data leaks between tests. The Postgres container is shared with
 * PostgresRepositoryTest and DoubleBookingTest.
 */
@SpringBootTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import(PostgresContainerConfig.class)
@Transactional
@Tag("external")
public class ReservationRepositoryTest {

    /**
     * Date prefix shared by every test reservation.
     */
    private static final String DAY = "2026-12-01T";

    /**
     * Repository under test.
     */
    @Autowired
    private ReservationRepository reservationRepository;

    /**
     * Repository used to save test spaces.
     */
    @Autowired
    private SpaceRepository spaceRepository;

    /**
     * Repository used to save the test place.
     */
    @Autowired
    private PlaceRepository placeRepository;

    /**
     * Repository used to save test bookers.
     */
    @Autowired
    private BookerRepository bookerRepository;

    /**
     * Used to write pending changes to the database and clear the
     * persistence context, so reads come from the database, not memory.
     */
    @Autowired
    private EntityManager entityManager;

    /**
     * Space that holds the existing 10:00-12:00 reservation.
     */
    private Space roomA;

    /**
     * Space with no reservations at the start of each test.
     */
    private Space roomB;

    /**
     * Booker who holds the existing reservation.
     */
    private Booker booker1;

    /**
     * Second booker, used for other reservations.
     */
    private Booker booker2;

    /**
     * Confirmed 10:00-12:00 reservation on Room A that most tests
     * compare against.
     */
    private Reservation existing;

    /**
     * Saves a place, two spaces, two bookers and one confirmed
     * reservation before each test.
     */
    @BeforeEach
    public void setUp() {
        final Place place = placeRepository.save(newPlace());
        roomA = spaceRepository.save(newSpace(place, "Room A"));
        roomB = spaceRepository.save(newSpace(place, "Room B"));
        booker1 = bookerRepository.save(new Booker("booker1", "Karin Novelia"));
        booker2 = bookerRepository.save(new Booker("booker2", "Shriya Mani"));

        existing = reservationRepository.save(
                newReservation(booker1, roomA, "10:00", "12:00"));
    }

    /**
     * Tests for {eservationRepository#hasOverlap.
     */
    @Nested
    @DisplayName("hasOverlap")
    class HasOverlap {

        /**
         * Windows that share any time with 10:00-12:00 conflict.
         *
         * @param start start of the new window, as HH:mm
         * @param end end of the new window, as HH:mm
         */
        @ParameterizedTest(name = "{0}-{1} overlaps 10:00-12:00")
        @CsvSource({
                "11:00, 13:00",
                "09:00, 11:00",
                "10:30, 11:30",
                "09:00, 13:00",
                "10:00, 12:00",
                "11:59, 12:30",
        })
        public void overlappingWindowsConflict(
                final String start, final String end) {
            assertTrue(reservationRepository.hasOverlap(
                    roomA.getSpaceId(), at(start), at(end)));
        }

        /**
         * Back-to-back and separate windows do not conflict.
         *
         * @param start start of the new window, as HH:mm
         * @param end end of the new window, as HH:mm
         */
        @ParameterizedTest(name = "{0}-{1} does not overlap 10:00-12:00")
        @CsvSource({
                "12:00, 13:00",
                "08:00, 10:00",
                "13:00, 14:00",
                "08:00, 09:00",
        })
        public void separateWindowsDoNotConflict(
                final String start, final String end) {
            assertFalse(reservationRepository.hasOverlap(
                    roomA.getSpaceId(), at(start), at(end)));
        }

        /**
         * A canceled reservation does not block its time slot.
         */
        @Test
        public void cancelledReservationIsIgnored() {
            final Reservation cancelled =
                    newReservation(booker1, roomB, "14:00", "16:00");
            cancelled.cancel(BigDecimal.ZERO);
            reservationRepository.save(cancelled);

            assertFalse(reservationRepository.hasOverlap(
                    roomB.getSpaceId(), at("14:00"), at("16:00")));
        }

        /**
         * A reservation on a different space does not conflict.
         */
        @Test
        public void reservationOnAnotherSpaceIsIgnored() {
            assertFalse(reservationRepository.hasOverlap(
                    roomB.getSpaceId(), at("10:00"), at("12:00")));
        }

        /**
         * The same clock times on a different day do not conflict.
         */
        @Test
        public void sameTimeOnAnotherDayDoesNotConflict() {
            assertFalse(reservationRepository.hasOverlap(
                    roomA.getSpaceId(),
                    LocalDateTime.parse("2026-12-02T10:00"),
                    LocalDateTime.parse("2026-12-02T12:00")));
        }

        /**
         * A completed reservation still blocks its slot. Only cancelled
         * reservations are ignored.
         */
        @Test
        public void completedReservationStillConflicts() {
            final Reservation completed =
                    newReservation(booker1, roomB, "14:00", "16:00");
            completed.setStatus(ReservationStatus.COMPLETED);
            reservationRepository.save(completed);

            assertTrue(reservationRepository.hasOverlap(
                    roomB.getSpaceId(), at("15:00"), at("17:00")));
        }

        /**
         * A space with no reservations never conflicts.
         */
        @Test
        public void emptySpaceNeverConflicts() {
            assertFalse(reservationRepository.hasOverlap(
                    roomB.getSpaceId(), at("00:00"), at("23:59")));
        }
    }

    /**
     * Tests for ReservationRepository#hasOverlapExcluding.
     */
    @Nested
    @DisplayName("hasOverlapExcluding")
    class HasOverlapExcluding {

        /**
         * Extending a reservation does not conflict with itself.
         */
        @Test
        public void reservationDoesNotConflictWithItself() {
            assertFalse(reservationRepository.hasOverlapExcluding(
                    roomA.getSpaceId(), at("10:00"), at("13:00"),
                    existing.getReservationId()));
        }

        /**
         * Excluding one reservation still detects clashes with others.
         */
        @Test
        public void otherReservationsStillConflict() {
            final Reservation later = reservationRepository.save(
                    newReservation(booker2, roomA, "13:00", "15:00"));

            assertTrue(reservationRepository.hasOverlapExcluding(
                    roomA.getSpaceId(), at("10:00"), at("14:00"),
                    existing.getReservationId()));

            assertTrue(reservationRepository.hasOverlapExcluding(
                    roomA.getSpaceId(), at("11:00"), at("13:00"),
                    later.getReservationId()));
        }

        /**
         * A canceled reservation does not block a modification.
         */
        @Test
        public void cancelledReservationIsIgnored() {
            final Reservation cancelled =
                    newReservation(booker2, roomA, "13:00", "15:00");
            cancelled.cancel(BigDecimal.ZERO);
            reservationRepository.save(cancelled);

            assertFalse(reservationRepository.hasOverlapExcluding(
                    roomA.getSpaceId(), at("10:00"), at("14:00"),
                    existing.getReservationId()));
        }
    }

    @Nested
    @DisplayName("hasOverlapExcluding, other ids")
    class HasOverlapExcludingOtherIds {

        /**
         * Excluding an id that does not exist excludes nothing, so the
         * query behaves like hasOverlap.
         */
        @Test
        public void unknownIdExcludesNothing() {
            assertTrue(reservationRepository.hasOverlapExcluding(
                    roomA.getSpaceId(), at("11:00"), at("13:00"), -1L));
        }

        /**
         * Excluding a reservation on another space does not hide a
         * clash on this one.
         */
        @Test
        public void excludingAReservationOnAnotherSpaceStillConflicts() {
            final Reservation onRoomB = reservationRepository.save(
                    newReservation(booker2, roomB, "10:00", "12:00"));

            assertTrue(reservationRepository.hasOverlapExcluding(
                    roomA.getSpaceId(), at("10:00"), at("12:00"),
                    onRoomB.getReservationId()));
        }
    }

    /**
     * Tests for
     * ReservationRepository#findActiveReservationsInWindow.
     */
    @Nested
    @DisplayName("findActiveReservationsInWindow")
    class FindActiveReservationsInWindow {

        /**
         * Returns confirmed reservations on the space that touch the
         * window, and leaves out canceled ones, ones outside the window
         * and ones on other spaces.
         */
        @Test
        public void returnsOnlyActiveReservationsInWindow() {
            final Reservation partlyInside = reservationRepository.save(
                    newReservation(booker2, roomA, "13:00", "15:00"));

            final Reservation cancelled =
                    newReservation(booker2, roomA, "16:00", "17:00");
            cancelled.cancel(BigDecimal.ZERO);
            reservationRepository.save(cancelled);

            reservationRepository.save(
                    newReservation(booker2, roomA, "18:00", "19:00"));
            reservationRepository.save(
                    newReservation(booker2, roomB, "11:00", "12:00"));

            final List<Reservation> found =
                    reservationRepository.findActiveReservationsInWindow(
                            roomA.getSpaceId(), at("11:00"), at("17:30"));

            assertEquals(
                    Set.of(existing.getReservationId(),
                            partlyInside.getReservationId()),
                    idsOf(found));
        }

        /**
         * Returns an empty list when nothing falls in the window.
         */
        @Test
        public void emptyWhenNothingInWindow() {
            assertTrue(reservationRepository.findActiveReservationsInWindow(
                            roomA.getSpaceId(), at("12:00"), at("14:00"))
                    .isEmpty());
        }

        /**
         * A reservation longer than the window, on both sides, is still
         * returned. The report clips it to the window.
         */
        @Test
        public void includesAReservationThatCoversTheWholeWindow() {
            assertEquals(Set.of(existing.getReservationId()),
                    idsOf(reservationRepository.findActiveReservationsInWindow(
                            roomA.getSpaceId(), at("10:30"), at("11:30"))));
        }

        /**
         * Completed reservations count toward the report.
         */
        @Test
        public void includesCompletedReservations() {
            existing.setStatus(ReservationStatus.COMPLETED);
            reservationRepository.save(existing);

            assertEquals(1, reservationRepository
                    .findActiveReservationsInWindow(
                            roomA.getSpaceId(), at("09:00"), at("13:00"))
                    .size());
        }
    }

    /**
     * Tests for ReservationRepository#findByBookerBookerId, which
     * the service uses to list a user's reservations.
     */
    @Nested
    @DisplayName("findByBookerBookerId")
    class FindByBookerBookerId {

        /**
         * Returns every reservation of that booker, on any space and in
         * any status, and none of anyone else's.
         */
        @Test
        public void returnsOnlyThatBookersReservations() {
            final Reservation booker1Cancelled =
                    newReservation(booker1, roomB, "14:00", "15:00");
            booker1Cancelled.cancel(BigDecimal.ZERO);
            reservationRepository.save(booker1Cancelled);
            reservationRepository.save(
                    newReservation(booker2, roomB, "16:00", "17:00"));

            assertEquals(
                    Set.of(existing.getReservationId(),
                            booker1Cancelled.getReservationId()),
                    idsOf(reservationRepository.findByBookerBookerId("booker1")));
        }

        /**
         * A booker with no reservations, and an id that is not a booker,
         * both give an empty list rather than an error.
         */
        @Test
        public void emptyForABookerWithoutReservations() {
            assertTrue(reservationRepository.findByBookerBookerId("B456")
                    .isEmpty());
            assertTrue(reservationRepository.findByBookerBookerId("nobody")
                    .isEmpty());
        }
    }

    /**
     * Tests for {@link ReservationRepository#existsBySpaceSpaceId}, which
     * the service uses to refuse deleting a space.
     */
    @Nested
    @DisplayName("existsBySpaceSpaceId")
    class ExistsBySpaceSpaceId {

        /**
         * True for a space with a reservation, false for one without.
         */
        @Test
        public void trueOnlyForASpaceWithReservations() {
            assertTrue(reservationRepository.existsBySpaceSpaceId(
                    roomA.getSpaceId()));
            assertFalse(reservationRepository.existsBySpaceSpaceId(
                    roomB.getSpaceId()));
        }

        /**
         * Documents current behavior: a canceled reservation still counts,
         * so a space whose only booking was canceled cannot be deleted.
         * Change this test if that rule changes.
         */
        @Test
        public void countsCancelledReservations() {
            final Reservation cancelled =
                    newReservation(booker2, roomB, "14:00", "15:00");
            cancelled.cancel(BigDecimal.ZERO);
            reservationRepository.save(cancelled);

            assertTrue(reservationRepository.existsBySpaceSpaceId(
                    roomB.getSpaceId()));
        }
    }

    /**
     * Tests how a Reservation is written to and read back from the
     * database. Each test flushes and clears the persistence context, so
     * the read comes from the database rather than Hibernate's memory.
     */
    @Nested
    @DisplayName("column mapping")
    class ColumnMapping {

        /**
         * Every field survives the round trip, money keeps 2 decimals,
         * and createdAt is set on insert.
         */
        @Test
        public void savedReservationReadsBackTheSame() {
            final Reservation saved = reservationRepository.save(
                    newReservation(booker2, roomB, "14:00", "15:30"));
            final Long id = saved.getReservationId();
            entityManager.flush();
            entityManager.clear();

            final Reservation loaded =
                    reservationRepository.findById(id).orElseThrow();

            assertEquals(at("14:00"), loaded.getStartTime());
            assertEquals(at("15:30"), loaded.getEndTime());
            assertEquals(4, loaded.getGroupSize());
            assertEquals(new BigDecimal("51.00"), loaded.getPrice());
            assertEquals(ReservationStatus.CONFIRMED, loaded.getStatus());
            assertEquals(0, BigDecimal.ZERO.compareTo(
                    loaded.getRefundAmount()));
            assertNotNull(loaded.getCreatedAt());
            assertEquals("booker2", loaded.getBooker().getBookerId());
            assertEquals(roomB.getSpaceId(), loaded.getSpace().getSpaceId());
        }

        /**
         * A cancellation's status, refund and time are stored.
         */
        @Test
        public void cancellationIsStored() {
            existing.cancel(new BigDecimal("25.50"));
            reservationRepository.save(existing);
            entityManager.flush();
            entityManager.clear();

            final Reservation loaded = reservationRepository
                    .findById(existing.getReservationId()).orElseThrow();

            assertEquals(ReservationStatus.CANCELLED, loaded.getStatus());
            assertEquals(new BigDecimal("25.50"), loaded.getRefundAmount());
            assertNotNull(loaded.getCancelledAt());
        }

        /**
         * Status is stored as its name, not its position in the enum, so
         * reordering the enum can't silently change saved data.
         */
        @Test
        public void statusIsStoredAsItsName() {
            entityManager.flush();

            final Object stored = entityManager.createNativeQuery(
                            "SELECT status FROM reservations"
                                    + " WHERE reservation_id = ?1")
                    .setParameter(1, existing.getReservationId())
                    .getSingleResult();

            assertEquals("CONFIRMED", stored.toString());
        }

        /**
         * The database refuses a reservation without a start time.
         */
        @Test
        public void startTimeIsRequired() {
            final Reservation noStart = new Reservation(booker1, roomB, null,
                    at("15:00"), 2, new BigDecimal("10.00"));

            assertThrows(DataIntegrityViolationException.class,
                    () -> reservationRepository.saveAndFlush(noStart));
        }
    }

    /**
     * Turns a time of day into a date-time on the test day.
     *
     * @param time the time, as HH:mm
     * @return the date-time on 2026-12-01
     */
    private static LocalDateTime at(final String time) {
        return LocalDateTime.parse(DAY + time);
    }

    /**
     * Builds a place open 08:00-22:00 in New York.
     *
     * @return an unsaved place
     */
    private static Place newPlace() {
        return new Place("Butler Library", "America/New_York",
                LocalTime.of(8, 0), LocalTime.of(22, 0), 24, 80);
    }

    /**
     * Builds a space for 8 people at 25.50 an hour.
     *
     * @param place the place the space belongs to
     * @param name the space name
     * @return an unsaved space
     */
    private static Space newSpace(final Place place, final String name) {
        return new Space(place, name, 8, new BigDecimal("25.50"),
                new HashSet<>());
    }

    /**
     * Builds a confirmed reservation for 4 people on the test day.
     *
     * @param booker the booker
     * @param space the space
     * @param start start time, as HH:mm
     * @param end end time, as HH:mm
     * @return an unsaved reservation
     */
    private static Reservation newReservation(final Booker booker,
                                              final Space space, final String start, final String end) {
        return new Reservation(booker, space, at(start), at(end), 4,
                new BigDecimal("51.00"));
    }

    /**
     * Collects the IDs of a list of reservations.
     *
     * @param reservations the reservations
     * @return their IDs
     */
    private static Set<Long> idsOf(final List<Reservation> reservations) {
        return reservations.stream()
                .map(Reservation::getReservationId)
                .collect(Collectors.toSet());
    }
}