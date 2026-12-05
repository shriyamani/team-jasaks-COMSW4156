package com.jasaks.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashSet;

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

/**
 * Class test for the Reservation entity.
 *
 * This class uses one object across several method calls, the way the
 * service does over a booking's life: construct, persist onCreate
 * modify through the setters, then cancel. It checks that state set by one
 * method is what the next method works from, for example that
 * cancel validates the refund against the price set by a modify,
 * not the original price.
 */
@Tag("class")
class ReservationClassTest {

    private static final LocalDateTime TEN = LocalDateTime.of(2030, 6, 3, 10, 0);
    private static final LocalDateTime NOON = LocalDateTime.of(2030, 6, 3, 12, 0);

    private Space roomA;
    private Space roomB;
    private Booker booker1;

    @BeforeEach
    void setUp() {
        Place place = new Place("Butler Library", "America/New_York",
                LocalTime.of(8, 0), LocalTime.of(20, 0), 24, 50);
        roomA = new Space(place, "Room A", 6, new BigDecimal("20.00"),
                new HashSet<>());
        roomB = new Space(place, "Room B", 12, new BigDecimal("30.00"),
                new HashSet<>());
        booker1 = new Booker("booker1", "Karin Novelia");
    }

    private Reservation newBooking() {
        return new Reservation(booker1, roomA, TEN, NOON, 4,
                new BigDecimal("40.00"));
    }

    /**
     * One reservation object from creation to cancellation. The steps share
     * the object and run in order, because each step builds on the last.
     */
    @Nested
    @DisplayName("one reservation from booking to cancellation")
    @TestInstance(TestInstance.Lifecycle.PER_CLASS)
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class Lifecycle {

        private Reservation booking;
        private Instant createdAt;

        @BeforeAll
        void book() {
            Place place = new Place("Butler Library", "America/New_York",
                    LocalTime.of(8, 0), LocalTime.of(20, 0), 24, 50);
            booking = new Reservation(new Booker("booker2", "Shriya Mani"),
                    new Space(place, "Room A", 6, new BigDecimal("20.00"),
                            new HashSet<>()),
                    TEN, NOON, 4, new BigDecimal("40.00"));
        }

        @Test
        @Order(1)
        void isConfirmedOnceSaved() {
            booking.onCreate();
            createdAt = booking.getCreatedAt();

            assertNotNull(createdAt);
            assertEquals(ReservationStatus.CONFIRMED, booking.getStatus());
        }

        @Test
        @Order(2)
        void canBeMovedToALongerWindowAndRepriced() {
            booking.setStartTime(TEN.plusHours(3));
            booking.setEndTime(NOON.plusHours(4));
            booking.setPrice(new BigDecimal("60.00"));

            assertEquals(TEN.plusHours(3), booking.getStartTime());
            assertEquals(NOON.plusHours(4), booking.getEndTime());
            assertEquals(ReservationStatus.CONFIRMED, booking.getStatus());
        }

        @Test
        @Order(3)
        void modifyingDoesNotChangeWhenItWasCreated() {
            assertSame(createdAt, booking.getCreatedAt());
        }

        @Test
        @Order(4)
        void refundIsCheckedAgainstTheNewPrice() {
            // 50.00 was more than the old price (40.00) but is within
            // the new one (60.00), so it is accepted now.
            booking.cancel(new BigDecimal("50.00"));

            assertEquals(ReservationStatus.CANCELLED, booking.getStatus());
            assertEquals(new BigDecimal("50.00"), booking.getRefundAmount());
            assertNotNull(booking.getCancelledAt());
        }

        @Test
        @Order(5)
        void aSecondCancelFailsAndKeepsTheFirstRefund() {
            Instant firstCancelledAt = booking.getCancelledAt();

            assertThrows(IllegalStateException.class,
                    () -> booking.cancel(BigDecimal.ZERO));

            assertEquals(new BigDecimal("50.00"), booking.getRefundAmount());
            assertSame(firstCancelledAt, booking.getCancelledAt());
        }
    }

    @Test
    void lowerPriceAfterAModifyMakesTheOldFullRefundInvalid() {
        Reservation booking = newBooking();
        booking.setPrice(new BigDecimal("20.00"));

        assertThrows(IllegalArgumentException.class,
                () -> booking.cancel(new BigDecimal("40.00")));
        booking.cancel(new BigDecimal("20.00"));
        assertEquals(new BigDecimal("20.00"), booking.getRefundAmount());
    }

    @Test
    void aFailedCancelLeavesTheBookingUsable() {
        Reservation booking = newBooking();

        assertThrows(IllegalArgumentException.class,
                () -> booking.cancel(new BigDecimal("-1.00")));
        booking.setSpace(roomB);
        booking.cancel(new BigDecimal("10.00"));

        assertEquals(ReservationStatus.CANCELLED, booking.getStatus());
        assertSame(roomB, booking.getSpace());
    }

    @Test
    void aCompletedBookingCannotBeCancelled() {
        Reservation booking = newBooking();
        booking.setStatus(ReservationStatus.COMPLETED);

        assertThrows(IllegalStateException.class,
                () -> booking.cancel(BigDecimal.ZERO));
        assertNull(booking.getCancelledAt());
    }

    @Test
    void settersAreRefusedAfterCancellation() {
        Reservation booking = newBooking();
        booking.cancel(new BigDecimal("40.00"));
        LocalDateTime start = booking.getStartTime();

        assertThrows(IllegalStateException.class,
                () -> booking.setPrice(new BigDecimal("10.00")));
        assertThrows(IllegalStateException.class,
                () -> booking.setStartTime(start.plusHours(1)));
        assertThrows(IllegalStateException.class,
                () -> booking.setEndTime(start.plusHours(3)));
        assertThrows(IllegalStateException.class,
                () -> booking.setGroupSize(1));
        assertThrows(IllegalStateException.class,
                () -> booking.setSpace(booking.getSpace()));

        assertEquals(new BigDecimal("40.00"), booking.getPrice());
        assertEquals(start, booking.getStartTime());
        assertEquals(new BigDecimal("40.00"), booking.getRefundAmount());
    }
}
