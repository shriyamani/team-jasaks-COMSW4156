package com.jasaks.service;

import static com.jasaks.support.InMemoryRepositories.fake;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.jasaks.dto.BookerRequest;
import com.jasaks.dto.BookerResponse;
import com.jasaks.model.Booker;
import com.jasaks.repository.BookerRepository;
import com.jasaks.support.InMemoryRepositories.Bookers;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Class test for BookerService.
 *
 * Its two units share state through the repository:
 * {registerBooker checks existsById, saves, and turns a
 * duplicate-key failure into 409; getBooker reads back what was
 * saved. These tests call them in sequence on one in-memory repository, so
 * each call sees what the previous one did. The Bookers}stand-in
 * behaves like the real repository for Persistable}bookers: a new
 * booker whose id is taken fails instead of overwriting.
 *
 */
@Tag("class")
class BookerServiceClassTest {

    private Bookers bookers;
    private BookerService service;

    @BeforeEach
    void setUp() {
        bookers = new Bookers();
        service = new BookerService(fake(BookerRepository.class, bookers));
    }

    @Test
    void aRegisteredBookerCanBeLookedUp() {
        BookerResponse registered =
                service.registerBooker(new BookerRequest("janice", "Janice Wong"));

        assertEquals(new BookerResponse("janice", "Janice Wong"), registered);
        assertEquals(registered, service.getBooker("janice"));
    }

    @Test
    void anUnknownIdIsNotFoundUntilItIsRegistered() {
        ResponseStatusException before = assertThrows(
                ResponseStatusException.class,
                () -> service.getBooker("janice"));
        assertEquals(HttpStatus.NOT_FOUND, before.getStatusCode());
        assertEquals("Booker not found: janice", before.getReason());

        service.registerBooker(new BookerRequest("janice", "Janice Wong"));

        assertEquals("Janice Wong", service.getBooker("janice").name());
    }

    @Test
    void registeringATakenIdIsAConflictAndKeepsTheFirstBooker() {
        service.registerBooker(new BookerRequest("janice", "Janice Wong"));

        ResponseStatusException e = assertThrows(
                ResponseStatusException.class,
                () -> service.registerBooker(
                        new BookerRequest("janice", "Someone Else")));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        assertEquals("Booker already exists: janice", e.getReason());
        assertEquals("Janice Wong", service.getBooker("janice").name());
    }

    @Test
    void idsAreCaseSensitive() {
        service.registerBooker(new BookerRequest("janice", "Janice Wong"));
        service.registerBooker(new BookerRequest("Janice", "Another Janice"));

        assertEquals("Janice Wong", service.getBooker("janice").name());
        assertEquals("Another Janice", service.getBooker("Janice").name());
    }

    /*
     * Two clients register the same id at once: both pass existsById, and
     * the database refuses the second insert. This stand-in plays the
     * database losing that race: the id looks free, but saving fails.
     */
    @Test
    void losingARaceAtTheDatabaseIsStillAConflict() {
        Object racing = new Object() {
            public boolean existsById(final String id) {
                return false;
            }

            public Booker saveAndFlush(final Booker b) {
                throw new DataIntegrityViolationException("duplicate key");
            }

            public Optional<Booker> findById(final String id) {
                return Optional.empty();
            }
        };
        BookerService racingService =
                new BookerService(fake(BookerRepository.class, racing));

        ResponseStatusException e = assertThrows(
                ResponseStatusException.class,
                () -> racingService.registerBooker(
                        new BookerRequest("janice", "Janice Wong")));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        assertInstanceOf(DataIntegrityViolationException.class, e.getCause());
    }
}
