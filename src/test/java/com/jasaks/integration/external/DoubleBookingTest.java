package com.jasaks.integration.external;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.jasaks.dto.ReservationRequest;
import com.jasaks.model.Booker;
import com.jasaks.model.Client;
import com.jasaks.model.Place;
import com.jasaks.model.ReservationStatus;
import com.jasaks.model.Space;
import com.jasaks.repository.BookerRepository;
import com.jasaks.repository.ClientRepository;
import com.jasaks.repository.PlaceRepository;
import com.jasaks.repository.ReservationRepository;
import com.jasaks.repository.SpaceRepository;
import com.jasaks.service.ReservationService;
import com.jasaks.support.PostgresContainerConfig;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * External integration: ReservationService with PostgreSQL transactions
 * (Testcontainers), under concurrent requests.
 */
@SpringBootTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import(PostgresContainerConfig.class)
@Tag("external")
class DoubleBookingTest {

    /** Several attempts, because a race only shows when the timing lines up. */
    private static final int SLOTS = 10;

    /** Registered client instance that every booking comes from. */
    private static final String CLIENT_ID = "double-booking-client";

    @Autowired
    private ReservationService service;
    @Autowired
    private ReservationRepository reservations;
    @Autowired
    private SpaceRepository spaces;
    @Autowired
    private PlaceRepository places;
    @Autowired
    private BookerRepository bookers;
    @Autowired
    private ClientRepository clients;

    private Space room;

    @BeforeEach
    void setUp() {
        Place place = places.save(new Place("Butler Library",
                "America/New_York", LocalTime.of(0, 0), LocalTime.of(23, 59),
                24, 50));
        room = spaces.save(new Space(place, "Room A", 6,
                new BigDecimal("20.00"), new HashSet<>()));
        bookers.save(new Booker("alex", "Alex Lee"));
        bookers.save(new Booker("sam", "Sam Park"));
        clients.save(new Client(CLIENT_ID, "Double Booking Client"));
    }

    @AfterEach
    void tearDown() {
        reservations.deleteAll();
        spaces.deleteAll();
        bookers.deleteAll();
        places.deleteAll();
        clients.deleteAll();
    }

    @Test
    void onlyOneOfTwoSimultaneousBookingsSucceeds() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int i = 0; i < SLOTS; i++) {
                LocalDateTime start = LocalDateTime.of(2030, 6, 3, 1 + 2 * i, 0);
                bookAtOnce(pool, start);
            }
        } finally {
            pool.shutdown();
        }

        for (int i = 0; i < SLOTS; i++) {
            LocalDateTime start = LocalDateTime.of(2030, 6, 3, 1 + 2 * i, 0);
            long active = reservations.findActiveReservationsInWindow(
                            room.getSpaceId(), start, start.plusHours(1)).stream()
                    .filter(r -> r.getStatus() == ReservationStatus.CONFIRMED)
                    .count();
            assertEquals(1, active, "bookings for the slot at " + start);
        }
    }

    private void bookAtOnce(final ExecutorService pool,
                            final LocalDateTime start) throws Exception {
        CountDownLatch go = new CountDownLatch(1);
        List<Future<?>> attempts = new ArrayList<>();
        for (String booker : List.of("alex", "sam")) {
            attempts.add(pool.submit(() -> {
                go.await();
                try {
                    service.createReservation(new ReservationRequest(booker,
                            room.getSpaceId(), start, start.plusHours(1), 2), CLIENT_ID);
                } catch (RuntimeException rejected) {
                    // 409 for the loser is the correct outcome.
                }
                return null;
            }));
        }
        go.countDown();
        for (Future<?> attempt : attempts) {
            attempt.get();
        }
    }
}