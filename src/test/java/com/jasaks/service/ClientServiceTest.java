package com.jasaks.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jasaks.dto.ClientRequest;
import com.jasaks.dto.ClientResponse;
import com.jasaks.model.Client;
import com.jasaks.repository.ClientRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

/**
 * Unit tests for {@link ClientService}.
 */
@ExtendWith(MockitoExtension.class)
public final class ClientServiceTest {

    /** Display name of the fixture client. */
    private static final String CLIENT_NAME = "Study Room App";

    /** Longest name accepted by bean validation. */
    private static final int MAX_NAME_LENGTH = 100;

    /** Version number of randomly generated UUIDs. */
    private static final int RANDOM_UUID_VERSION = 4;

    /** Mocked client repository. */
    @Mock
    private ClientRepository clientRepository;

    /** Service under test. */
    @InjectMocks
    private ClientService clientService;

    /** Fixture registration request. */
    private ClientRequest request;

    /**
     * Creates fresh fixtures for every test.
     */
    @BeforeEach
    public void setUp() {
        request = new ClientRequest(CLIENT_NAME);
    }

    /**
     * Stubs the repository so save echoes the entity it receives.
     */
    private void stubEchoSave() {
        when(clientRepository.save(any(Client.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    /**
     * Tests for persisting and mapping a client registration.
     */
    @Nested
    final class RegisterOperations {

        /**
         * A valid request is saved once and mapped into the response.
         */
        @Test
        public void testRegisterValidClient() {
            stubEchoSave();

            final ClientResponse response =
                    clientService.registerClient(request);

            final ArgumentCaptor<Client> saved =
                    ArgumentCaptor.forClass(Client.class);
            verify(clientRepository).save(saved.capture());
            assertEquals(CLIENT_NAME, saved.getValue().getName());
            assertEquals(saved.getValue().getClientId(), response.clientId());
            assertEquals(CLIENT_NAME, response.name());
            assertEquals(saved.getValue().getCreatedAt(),
                    response.createdAt());
        }

        /**
         * The registration timestamp is taken at the moment of the call.
         */
        @Test
        public void testRegisterSetsCreatedAtToNow() {
            stubEchoSave();
            final Instant before = Instant.now();

            final ClientResponse response =
                    clientService.registerClient(request);

            final Instant after = Instant.now();
            assertNotNull(response.createdAt());
            assertFalse(response.createdAt().isBefore(before));
            assertFalse(response.createdAt().isAfter(after));
        }

        /**
         * The response is built from the entity the repository returns,
         * not from the request.
         */
        @Test
        public void testRegisterMapsSavedEntity() {
            final Client stored = new Client("stored-id", "Stored Name");
            when(clientRepository.save(any(Client.class))).thenReturn(stored);

            final ClientResponse response =
                    clientService.registerClient(request);

            assertEquals("stored-id", response.clientId());
            assertEquals("Stored Name", response.name());
            assertEquals(stored.getCreatedAt(), response.createdAt());
        }

        /**
         * A name at the maximum valid length is saved unchanged.
         */
        @Test
        public void testRegisterAtMaximumNameLength() {
            stubEchoSave();
            final String longName = "n".repeat(MAX_NAME_LENGTH);

            final ClientResponse response = clientService.registerClient(
                    new ClientRequest(longName));

            assertEquals(longName, response.name());
        }

        /**
         * Blank and over-length names are rejected by {@code @Valid} in the
         * controller; the service does not recheck them.
         */
        @Test
        public void testRegisterLeavesBeanValidationToController() {
            stubEchoSave();
            final String tooLong = "n".repeat(MAX_NAME_LENGTH + 1);

            assertEquals(tooLong, clientService.registerClient(
                    new ClientRequest(tooLong)).name());
            assertEquals(" ", clientService.registerClient(
                    new ClientRequest(" ")).name());
        }

        /**
         * Repository failures are not mapped by the service and propagate.
         */
        @Test
        public void testRegisterRepositoryFailurePropagates() {
            when(clientRepository.save(any(Client.class)))
                    .thenThrow(new DataAccessResourceFailureException("down"));

            assertThrows(DataAccessResourceFailureException.class,
                    () -> clientService.registerClient(request));
        }

        /**
         * A null request causes a NullPointerException before any
         * repository call.
         */
        @Test
        public void testRegisterWithNullRequestThrows() {
            assertThrows(NullPointerException.class,
                    () -> clientService.registerClient(null));

            verifyNoInteractions(clientRepository);
        }
    }

    /**
     * Tests for the generated client identifier.
     */
    @Nested
    final class IdentifierGeneration {

        /**
         * The generated ID is a canonical random (version 4) UUID.
         */
        @Test
        public void testGeneratedIdIsRandomUuid() {
            stubEchoSave();

            final ClientResponse response =
                    clientService.registerClient(request);

            final UUID parsed = UUID.fromString(response.clientId());
            assertEquals(RANDOM_UUID_VERSION, parsed.version());
            assertEquals(parsed.toString(), response.clientId());
        }

        /**
         * Two registrations with different names get different IDs.
         */
        @Test
        public void testTwoRegistrationsGetDifferentIds() {
            stubEchoSave();

            final ClientResponse first = clientService.registerClient(
                    new ClientRequest("App One"));
            final ClientResponse second = clientService.registerClient(
                    new ClientRequest("App Two"));

            assertNotEquals(first.clientId(), second.clientId());
        }

        /**
         * Names are not unique: registering the same name twice creates
         * two separate clients with different IDs.
         */
        @Test
        public void testDuplicateNameCreatesSeparateClients() {
            stubEchoSave();

            clientService.registerClient(request);
            clientService.registerClient(request);

            final ArgumentCaptor<Client> saved =
                    ArgumentCaptor.forClass(Client.class);
            verify(clientRepository, times(2)).save(saved.capture());
            final List<Client> clients = saved.getAllValues();
            assertEquals(CLIENT_NAME, clients.get(0).getName());
            assertEquals(CLIENT_NAME, clients.get(1).getName());
            assertNotEquals(clients.get(0).getClientId(),
                    clients.get(1).getClientId());
        }
    }
}
