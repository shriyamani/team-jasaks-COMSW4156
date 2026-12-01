package com.jasaks.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jasaks.dto.ClientRequest;
import com.jasaks.dto.ClientResponse;
import com.jasaks.model.Client;
import com.jasaks.repository.ClientRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Unit tests for ClientService using a mocked repo.
 */
@ExtendWith(MockitoExtension.class)
public final class ClientServiceTest {

    /** Mocked repo to simulate saving registered clients. */
    @Mock
    private ClientRepository clientRepository;

    /** ClientService instance under test. */
    @InjectMocks
    private ClientService clientService;

    /**
     * Checks that registering a client generates an ID and saves it.
     */
    @Test
    void registerClientGeneratesIdAndSaves() {
        final ClientRequest request = new ClientRequest("Study Room App");
        when(clientRepository.save(any(Client.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        final ClientResponse response = clientService.registerClient(request);

        assertNotNull(response.clientId());
        assertNotNull(response.createdAt());
        assertEquals("Study Room App", response.name());
        verify(clientRepository).save(any(Client.class));
    }
}
