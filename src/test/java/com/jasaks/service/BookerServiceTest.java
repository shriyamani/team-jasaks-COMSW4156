package com.jasaks.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jasaks.dto.BookerRequest;
import com.jasaks.dto.BookerResponse;
import com.jasaks.model.Booker;
import com.jasaks.repository.BookerRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Unit tests for BookerService using a mocked repo.
 */
@ExtendWith(MockitoExtension.class)
public final class BookerServiceTest {

    /** Mocked repo to simulate database lookups and saves. */
    @Mock
    private BookerRepository bookerRepository;

    /** BookerService instance under test. */
    @InjectMocks
    private BookerService bookerService;

    /**
     * Checks that a new booker is saved and returned when the ID is free.
     */
    @Test
    void registerBookerSuccess() {
        final BookerRequest request = new BookerRequest("alice", "Alice");
        when(bookerRepository.existsById("alice")).thenReturn(false);
        when(bookerRepository.save(any(Booker.class)))
                .thenReturn(new Booker("alice", "Alice"));

        final BookerResponse response = bookerService.registerBooker(request);

        assertEquals("alice", response.bookerId());
        assertEquals("Alice", response.name());
        verify(bookerRepository).save(any(Booker.class));
    }

    /**
     * Checks that a duplicate bookerId throws 409 Conflict without saving.
     */
    @Test
    void registerBookerConflict() {
        final BookerRequest request = new BookerRequest("alice", "Alice");
        when(bookerRepository.existsById("alice")).thenReturn(true);

        final ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> bookerService.registerBooker(request));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(bookerRepository, never()).save(any(Booker.class));
    }
}
