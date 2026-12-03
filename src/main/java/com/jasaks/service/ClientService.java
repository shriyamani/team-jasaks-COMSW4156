package com.jasaks.service;

import com.jasaks.dto.ClientRequest;
import com.jasaks.dto.ClientResponse;
import com.jasaks.model.Client;
import com.jasaks.repository.ClientRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Logic for registering client applications.
 */
@Service
public class ClientService {

    /** Database repository used to save and validate clients. */
    private final ClientRepository clientRepository;

    /**
     * Creates a ClientService with the required repository.
     *
     * @param clientRepository repository for client persistence
     */
    public ClientService(final ClientRepository clientRepository) {
        this.clientRepository = clientRepository;
    }

    /**
     * Generates a unique clientId, saves the client, and returns its details.
     *
     * @param request the client name from the API request
     * @return the newly registered client with its generated clientId
     */
    @Transactional
    public ClientResponse registerClient(final ClientRequest request) {
        final String clientId = UUID.randomUUID().toString();
        final Client saved = clientRepository.save(
                new Client(clientId, request.name()));
        return ClientResponse.from(saved);
    }
}
