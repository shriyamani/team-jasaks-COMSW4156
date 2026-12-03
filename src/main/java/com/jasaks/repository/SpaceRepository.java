package com.jasaks.repository;

import com.jasaks.model.Space;
import org.springframework.data.jpa.repository.JpaRepository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

import java.util.List;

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
     * (SELECT ... FOR UPDATE), so bookings for the same space happen one at a time.
     *
     * @param spaceId id of the space
     * @return the space, if it exists
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Space s WHERE s.spaceId = :spaceId")
    Optional<Space> findByIdForUpdate(@Param("spaceId") Long spaceId);
}
