package com.jasaks.integration.external;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jasaks.dto.BookerRequest;
import com.jasaks.repository.BookerRepository;
import com.jasaks.service.BookerService;
import com.jasaks.support.PostgresContainerConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * External integration: BookerService + PostgreSQL transactions
 * (Testcontainers), under concurrent registrations.
 *
 * registerBooker checks existsById and then inserts. Two requests for the
 * same id at the same moment can both pass the check; the database's
 * primary key then refuses the second insert, and the service must turn
 * that into 409, not 500. This test sends pairs of identical registrations
 * from two threads at once and checks that each id ends up with one
 * booker, one 201 and one 409.
 *
 * It is not {@code @Transactional}: each thread must commit for real, so
 * the bookers it made are deleted by hand in {@code tearDown}. Needs Docker
 * running.
 */
@SpringBootTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import(PostgresContainerConfig.class)
@Tag("external")
class ConcurrentRegistrationTest {

    /** Several attempts, because a race only shows when the timing lines up. */
    private static final int IDS = 10;

    @Autowired
    private BookerService service;
    @Autowired
    private BookerRepository bookers;

    private final List<String> ids = new ArrayList<>();

    @AfterEach
    void tearDown() {
        bookers.deleteAllById(ids);
    }

    @Test
    void oneOfTwoSimultaneousRegistrationsWinsAndTheOtherIsAConflict()
            throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int i = 0; i < IDS; i++) {
                String id = "race-" + i;
                ids.add(id);

                List<Object> outcomes = registerAtOnce(pool, id);

                assertEquals(1, outcomes.stream()
                                .filter(o -> o instanceof String).count(),
                        "successful registrations of " + id);
                for (Object o : outcomes) {
                    if (o instanceof ResponseStatusException e) {
                        assertEquals(HttpStatus.CONFLICT, e.getStatusCode(),
                                "the losing registration of " + id);
                    } else {
                        assertTrue(o instanceof String,
                                "unexpected outcome for " + id + ": " + o);
                    }
                }
                assertTrue(bookers.existsById(id));
            }
        } finally {
            pool.shutdown();
        }
        assertEquals(IDS, bookers.findAllById(ids).size());
    }

    /**
     * Registers {@code id} from two threads released together. Each outcome
     * is the registered name on success, or the exception thrown.
     */
    private List<Object> registerAtOnce(final ExecutorService pool,
                                        final String id) throws Exception {
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Object>> attempts = new ArrayList<>();
        for (String name : List.of("First", "Second")) {
            attempts.add(pool.submit(() -> {
                go.await();
                try {
                    return (Object) service.registerBooker(
                            new BookerRequest(id, name)).name();
                } catch (RuntimeException e) {
                    return e;
                }
            }));
        }
        go.countDown();
        List<Object> outcomes = new ArrayList<>();
        for (Future<Object> attempt : attempts) {
            outcomes.add(attempt.get());
        }
        return outcomes;
    }
}
