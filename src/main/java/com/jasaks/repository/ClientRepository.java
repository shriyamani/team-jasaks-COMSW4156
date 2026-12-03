package com.jasaks.repository;

import com.jasaks.model.Client;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository for persisting and looking up registered clients.
 */
public interface ClientRepository extends JpaRepository<Client, String> {
}
