package com.jasaks.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.jasaks.dto.BookerRequest;
import com.jasaks.dto.BookerResponse;
import com.jasaks.model.Booker;
import com.jasaks.repository.BookerRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Unit tests for {@link BookerService}.
 */
@ExtendWith(MockitoExtension.class)
public final class BookerServiceTest {

    /** Identifier of the fixture booker. */
    private static final String BOOKER_ID = "jsw2219";

    /** Display name of the fixture booker. */
    private static final String BOOKER_NAME = "Jane Smith";

    /** Identifier used to model a booker that does not exist. */
    private static final String MISSING_ID = "missing";

    /** Longest bookerId accepted by bean validation. */
    private static final int MAX_BOOKER_ID_LENGTH = 64;

    /** Longest name accepted by bean validation. */
    private static final int MAX_NAME_LENGTH = 100;

    /** Mocked booker repository. */
    @Mock
    private BookerRepository bookerRepository;

    /** Service under test. */
    @InjectMocks
    private BookerService bookerService;

    /** Fixture booker as stored in the database. */
    private Booker booker;

    /** Fixture registration request for the fixture booker. */
    private BookerRequest request;

    /**
     * Creates fresh fixtures for every test.
     */
    @BeforeEach
    public void setUp() {
        booker = new Booker(BOOKER_ID, BOOKER_NAME);
        request = new BookerRequest(BOOKER_ID, BOOKER_NAME);
    }

    /**
     * Stubs the repository so the fixture ID is free and save echoes
     * the entity it receives.
     */
    private void stubFreeIdAndEchoSave() {
        when(bookerRepository.existsById(BOOKER_ID)).thenReturn(false);
        when(bookerRepository.saveAndFlush(any(Booker.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    /**
     * Tests for looking up a booker by ID.
     */
    @Nested
    final class LookupOperations {

        /**
         * An existing ID is mapped into the response record.
         */
        @Test
        public void testGetBookerReturnsMappedResponse() {
            when(bookerRepository.findById(BOOKER_ID))
                    .thenReturn(Optional.of(booker));

            final BookerResponse response = bookerService.getBooker(BOOKER_ID);

            assertEquals(BOOKER_ID, response.bookerId());
            assertEquals(BOOKER_NAME, response.name());
        }

        /**
         * A lookup is read-only and never writes to the repository.
         */
        @Test
        public void testGetBookerDoesNotWrite() {
            when(bookerRepository.findById(BOOKER_ID))
                    .thenReturn(Optional.of(booker));

            bookerService.getBooker(BOOKER_ID);

            verify(bookerRepository).findById(BOOKER_ID);
            verifyNoMoreInteractions(bookerRepository);
        }

        /**
         * A missing ID is the invalid not-found partition and the message
         * names the requested ID.
         */
        @Test
        public void testGetBookerMissingThrowsNotFound() {
            when(bookerRepository.findById(MISSING_ID))
                    .thenReturn(Optional.empty());

            final ResponseStatusException error = assertThrows(
                    ResponseStatusException.class,
                    () -> bookerService.getBooker(MISSING_ID));

            assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
            assertTrue(error.getReason().contains(MISSING_ID));
        }

        /**
         * IDs are matched exactly: a differently cased ID is a different,
         * unknown booker.
         */
        @Test
        public void testGetBookerIsCaseSensitive() {
            when(bookerRepository.findById("JSW2219"))
                    .thenReturn(Optional.empty());

            final ResponseStatusException error = assertThrows(
                    ResponseStatusException.class,
                    () -> bookerService.getBooker("JSW2219"));

            assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
            verify(bookerRepository, never()).findById(BOOKER_ID);
        }

        /**
         * A blank ID is not rejected by the service itself; it is an
         * unknown lookup that yields 404.
         */
        @Test
        public void testGetBookerBlankIdIsUnknownLookup() {
            when(bookerRepository.findById(""))
                    .thenReturn(Optional.empty());

            final ResponseStatusException error = assertThrows(
                    ResponseStatusException.class,
                    () -> bookerService.getBooker(""));

            assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        }
    }

    /**
     * Tests for registering a booker.
     */
    @Nested
    final class RegisterOperations {

        /**
         * A free ID is saved as a new entity built from the request.
         */
        @Test
        public void testRegisterValidBooker() {
            stubFreeIdAndEchoSave();

            final BookerResponse response =
                    bookerService.registerBooker(request);

            final ArgumentCaptor<Booker> saved =
                    ArgumentCaptor.forClass(Booker.class);
            verify(bookerRepository).saveAndFlush(saved.capture());
            assertEquals(BOOKER_ID, saved.getValue().getBookerId());
            assertEquals(BOOKER_NAME, saved.getValue().getName());
            assertTrue(saved.getValue().isNew());
            assertEquals(BOOKER_ID, response.bookerId());
            assertEquals(BOOKER_NAME, response.name());
        }

        /**
         * The response is built from the entity the repository returns,
         * not from the request.
         */
        @Test
        public void testRegisterMapsSavedEntity() {
            when(bookerRepository.existsById(BOOKER_ID)).thenReturn(false);
            when(bookerRepository.saveAndFlush(any(Booker.class)))
                    .thenReturn(new Booker(BOOKER_ID, "Stored Name"));

            final BookerResponse response =
                    bookerService.registerBooker(request);

            assertEquals("Stored Name", response.name());
        }

        /**
         * The duplicate check runs before the insert.
         */
        @Test
        public void testRegisterChecksExistenceBeforeSaving() {
            stubFreeIdAndEchoSave();

            bookerService.registerBooker(request);

            final InOrder order = inOrder(bookerRepository);
            order.verify(bookerRepository).existsById(BOOKER_ID);
            order.verify(bookerRepository).saveAndFlush(any(Booker.class));
        }

        /**
         * An existing ID gives 409 conflict and nothing is saved.
         */
        @Test
        public void testRegisterDuplicateIdThrowsConflict() {
            when(bookerRepository.existsById(BOOKER_ID)).thenReturn(true);

            final ResponseStatusException error = assertThrows(
                    ResponseStatusException.class,
                    () -> bookerService.registerBooker(request));

            assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
            assertTrue(error.getReason().contains(BOOKER_ID));
            verify(bookerRepository, never()).saveAndFlush(any(Booker.class));
        }

        /**
         * A concurrent insert that passes the existence check but fails
         * the primary-key constraint is mapped to 409, keeping the cause.
         */
        @Test
        public void testRegisterConcurrentInsertThrowsConflict() {
            final DataIntegrityViolationException cause =
                    new DataIntegrityViolationException("duplicate key");
            when(bookerRepository.existsById(BOOKER_ID)).thenReturn(false);
            when(bookerRepository.saveAndFlush(any(Booker.class)))
                    .thenThrow(cause);

            final ResponseStatusException error = assertThrows(
                    ResponseStatusException.class,
                    () -> bookerService.registerBooker(request));

            assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
            assertSame(cause, error.getCause());
        }

        /**
         * Only integrity violations are mapped to 409; other data-access
         * failures propagate unchanged.
         */
        @Test
        public void testRegisterOtherDataAccessFailurePropagates() {
            when(bookerRepository.existsById(BOOKER_ID)).thenReturn(false);
            when(bookerRepository.saveAndFlush(any(Booker.class)))
                    .thenThrow(new QueryTimeoutException("timeout"));

            assertThrows(QueryTimeoutException.class,
                    () -> bookerService.registerBooker(request));
        }

        /**
         * IDs that differ only by case are distinct; the service passes the
         * ID to the repository unchanged.
         */
        @Test
        public void testRegisterDoesNotNormalizeIdCase() {
            when(bookerRepository.existsById("JSW2219")).thenReturn(false);
            when(bookerRepository.saveAndFlush(any(Booker.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            final BookerResponse response = bookerService.registerBooker(
                    new BookerRequest("JSW2219", BOOKER_NAME));

            assertEquals("JSW2219", response.bookerId());
            verify(bookerRepository, never()).existsById(BOOKER_ID);
        }

        /**
         * Values at the maximum valid lengths are saved unchanged.
         */
        @Test
        public void testRegisterAtMaximumLengthBoundaries() {
            final String longId = "a".repeat(MAX_BOOKER_ID_LENGTH);
            final String longName = "n".repeat(MAX_NAME_LENGTH);
            when(bookerRepository.existsById(longId)).thenReturn(false);
            when(bookerRepository.saveAndFlush(any(Booker.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            final BookerResponse response = bookerService.registerBooker(
                    new BookerRequest(longId, longName));

            assertEquals(longId, response.bookerId());
            assertEquals(longName, response.name());
        }

        /**
         * Length, blank, and pattern rules are enforced by {@code @Valid}
         * in the controller; the service does not recheck them.
         */
        @Test
        public void testRegisterLeavesBeanValidationToController() {
            final String tooLongId = "a".repeat(MAX_BOOKER_ID_LENGTH + 1);
            when(bookerRepository.existsById(tooLongId)).thenReturn(false);
            when(bookerRepository.saveAndFlush(any(Booker.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            final BookerResponse response = bookerService.registerBooker(
                    new BookerRequest(tooLongId, " "));

            assertEquals(tooLongId, response.bookerId());
            assertEquals(" ", response.name());
        }

        /**
         * A null request causes a NullPointerException before any
         * repository call.
         */
        @Test
        public void testRegisterWithNullRequestThrows() {
            assertThrows(NullPointerException.class,
                    () -> bookerService.registerBooker(null));

            verifyNoMoreInteractions(bookerRepository);
        }
    }
}
