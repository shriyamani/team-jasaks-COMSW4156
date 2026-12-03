package com.jasaks.dto;

import com.jasaks.model.Client;

import java.time.Instant;

/**
 * Response body returned after registering a client application.
 *
 * @param clientId generated unique identifier for the client
 * @param name display name of the client application
 * @param createdAt timestamp when the client registered
 */
public record ClientResponse(
        String clientId,
        String name,
        Instant createdAt
) {
    /**
     * Converts a saved Client entity into an API response object.
     *
     * @param client the saved client entity
     * @return the response object sent back as JSON
     */
    public static ClientResponse from(final Client client) {
        return new ClientResponse(
                client.getClientId(),
                client.getName(),
                client.getCreatedAt()
        );
    }
}
