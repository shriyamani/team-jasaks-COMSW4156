package com.jasaks.repository;

import com.jasaks.model.Space;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Repository for {@link Space} entities.
 */
public interface SpaceRepository extends JpaRepository<Space, Long> {
    /**
     * Returns all the spaces in a given place
     * (ex: all the rooms in a given building).
     *
     * @param placeId id of the place
     * @return the spaces in the place
     */
    List<Space> findByPlacePlaceId(Long placeId);

    /**
     * Loads a space and locks its row until the current transaction ends
     * (SELECT ... FOR UPDATE on Postgres). A second transaction that asks
     * for the same lock waits here, so two bookings for one space are
     * checked one after the other, never at the same time.
     *
     * @param spaceId id of the space
     * @return the space, if it exists
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Space s WHERE s.spaceId = :spaceId")
    Optional<Space> lockById(@Param("spaceId") Long spaceId);
}
