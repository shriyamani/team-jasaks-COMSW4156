package com.jasaks.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Registered client application that calls the space booking API.
 */
@Entity
@Table(name = "clients")
public class Client {

    /** Unique identifier issued to the client application. */
    @Id
    @Column(nullable = false)
    private String clientId;

    /** Display name of the client application. */
    @Column(nullable = false)
    private String name;

    /** Exact timestamp when the client registered. */
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    /** No-arg constructor required by JPA. */
    protected Client() {
    }

    /**
     * Creates a new registered client with the current timestamp.
     *
     * @param clientId unique identifier assigned to the client
     * @param name display name of the client application
     */
    public Client(final String clientId, final String name) {
        this.clientId = clientId;
        this.name = name;
        this.createdAt = Instant.now();
    }

    /**
     * Returns the client identifier.
     *
     * @return the clientId
     */
    public String getClientId() {
        return clientId;
    }

    /**
     * Returns the client application name.
     *
     * @return the client name
     */
    public String getName() {
        return name;
    }

    /**
     * Updates the client application name.
     *
     * @param name the new client name
     */
    public void setName(final String name) {
        this.name = name;
    }

    /**
     * Returns when the client was registered.
     *
     * @return the registration timestamp
     */
    public Instant getCreatedAt() {
        return createdAt;
    }
}
