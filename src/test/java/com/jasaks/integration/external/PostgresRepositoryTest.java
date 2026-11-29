package com.jasaks.integration.external;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.jasaks.model.Place;
import com.jasaks.model.Space;
import com.jasaks.repository.PlaceRepository;
import com.jasaks.repository.SpaceRepository;
import com.jasaks.support.PostgresContainerConfig;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.IncorrectResultSizeDataAccessException;
import org.springframework.transaction.annotation.Transactional;

/**
 * External integration: PlaceRepository and SpaceRepository with JPA/Hibernate
 * and a real PostgreSQL database (Testcontainers).
 *
 * Both nested classes share one Spring context, so the Postgres container
 * starts once for the whole file. Each test saves the places "Butler
 * Library" and "Lerner Hall" first, and runs in a transaction that is rolled
 * back. ReservationRepository has its own file (ReservationRepositoryTest).
 *
 * Needs Docker running.
 */
@SpringBootTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import(PostgresContainerConfig.class)
@Transactional
@Tag("external")
class PostgresRepositoryTest {

    @Autowired
    private PlaceRepository places;

    private Place butler;
    private Place lerner;

    @BeforeEach
    void savePlaces() {
        butler = places.save(place("Butler Library"));
        lerner = places.save(place("Lerner Hall"));
    }

    private static Place place(final String name) {
        return new Place(name, "America/New_York", LocalTime.of(8, 0),
                LocalTime.of(20, 0), 24, 50);
    }

    /**
     * PlaceRepository.findIdByName: the handwritten JPQL the space search
     * endpoint uses to turn a place name into an id.
     */
    @Nested
    class PlaceLookupByName {

        @Test
        void findsTheIdForAnExactName() {
            assertEquals(butler.getPlaceId(),
                    places.findIdByName("Butler Library"));
        }

        @Test
        void returnsNullForAnUnknownName() {
            assertNull(places.findIdByName("Nowhere"));
        }

        @Test
        void matchingIsCaseSensitiveAndExact() {
            assertNull(places.findIdByName("butler library"));
            assertNull(places.findIdByName("Butler"));
            assertNull(places.findIdByName("Butler Library "));
        }

        /*
         * Documents current behavior: place names are not unique, and two
         * places with one name make the query fail. The search endpoint then
         * returns 500. Add a unique constraint on placeName (and flip this
         * test to expect the second save to fail) or change the query.
         */
        @Test
        void twoPlacesWithTheSameNameMakeTheLookupFail() {
            places.save(place("Butler Library"));

            assertThrows(IncorrectResultSizeDataAccessException.class,
                    () -> places.findIdByName("Butler Library"));
        }
    }

    /**
     * SpaceRepository: the derived query findByPlacePlaceId, and how a Space
     * is stored. Its amenities live in a separate element-collection table,
     * and its hourly rate is a 2-decimal number. Each mapping test flushes
     * and clears the persistence context, so reads come from Postgres, not
     * memory.
     */
    @Nested
    class SpaceStorage {

        @Autowired
        private SpaceRepository spaces;
        @Autowired
        private EntityManager entityManager;

        @Test
        void findByPlaceReturnsOnlyThatPlacesSpaces() {
            Space a = spaces.save(space(butler, "Room A", Set.of()));
            Space b = spaces.save(space(butler, "Room B", Set.of()));
            spaces.save(space(lerner, "Party Space", Set.of()));

            List<Long> ids = spaces.findByPlacePlaceId(butler.getPlaceId())
                    .stream().map(Space::getSpaceId).sorted().toList();

            assertEquals(List.of(a.getSpaceId(), b.getSpaceId()), ids);
        }

        @Test
        void findByPlaceIsEmptyForAPlaceWithNoSpaces() {
            assertEquals(List.of(),
                    spaces.findByPlacePlaceId(lerner.getPlaceId()));
        }

        @Test
        void amenitiesAndRateReadBackTheSame() {
            Long id = spaces.save(space(butler, "Room A",
                    Set.of("wifi", "projector"))).getSpaceId();
            clear();

            Space loaded = spaces.findById(id).orElseThrow();

            assertEquals(Set.of("wifi", "projector"), loaded.getAmenities());
            assertEquals(new BigDecimal("25.50"), loaded.getHourlyRate());
            assertEquals(butler.getPlaceId(), loaded.getPlace().getPlaceId());
        }

        @Test
        void replacingAmenitiesRewritesTheCollectionTable() {
            Space room = spaces.save(space(butler, "Room A", Set.of("wifi")));
            clear();

            Space loaded = spaces.findById(room.getSpaceId()).orElseThrow();
            loaded.setAmenities(Set.of("projector", "whiteboard"));
            spaces.save(loaded);
            clear();

            assertEquals(Set.of("projector", "whiteboard"),
                    spaces.findById(room.getSpaceId()).orElseThrow()
                            .getAmenities());
            assertEquals(2L, amenityRows(room.getSpaceId()));
        }

        @Test
        void deletingASpaceRemovesItsAmenityRows() {
            Space room = spaces.save(space(butler, "Room A",
                    Set.of("wifi", "projector")));
            clear();
            assertEquals(2L, amenityRows(room.getSpaceId()));

            spaces.deleteById(room.getSpaceId());
            clear();

            assertEquals(0L, amenityRows(room.getSpaceId()));
        }

        private long amenityRows(final Long spaceId) {
            return ((Number) entityManager.createNativeQuery(
                            "SELECT COUNT(*) FROM space_amenities"
                                    + " WHERE space_space_id = ?1")
                    .setParameter(1, spaceId)
                    .getSingleResult()).longValue();
        }

        private void clear() {
            entityManager.flush();
            entityManager.clear();
        }

        private Space space(final Place at, final String name,
                            final Set<String> amenities) {
            return new Space(at, name, 8, new BigDecimal("25.50"),
                    new HashSet<>(amenities));
        }
    }
}
