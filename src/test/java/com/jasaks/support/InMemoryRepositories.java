package com.jasaks.support;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.jasaks.model.Booker;
import com.jasaks.model.Client;
import com.jasaks.model.Place;
import com.jasaks.model.Reservation;
import com.jasaks.model.ReservationStatus;
import com.jasaks.model.Space;
import org.springframework.dao.DataIntegrityViolationException;

import javax.swing.text.html.Option;

/**
 * In-memory stand-ins for the JPA repositories, shared by the class tests.
 *
 * Usage:
 * InMemoryRepositories.Reservations reservations = new Reservations();
 * ReservationRepository repo = fake(ReservationRepository.class, reservations);
 */
public final class InMemoryRepositories {

    private InMemoryRepositories() {
    }

    /**
     * Makes a repository interface backed by a plain object. Each call is
     * forwarded to the object's method with the same name and number of
     * arguments. A repository method the object lacks throws, so a test
     * fails loudly if the service starts using a query nobody faked.
     *
     * @param type the repository interface
     * @param impl the object that does the work
     * @param <R>  the repository type
     * @return a repository backed by {@code impl}
     */
    @SuppressWarnings("unchecked")
    public static <R> R fake(final Class<R> type, final Object impl) {
        return (R) Proxy.newProxyInstance(type.getClassLoader(),
                new Class<?>[] {type}, (proxy, method, args) -> {
                    int argCount = args == null ? 0 : args.length;
                    switch (method.getName()) {
                        case "toString":
                            if (argCount == 0) {
                                return "in-memory " + type.getSimpleName();
                            }
                            break;
                        case "hashCode":
                            if (argCount == 0) {
                                return System.identityHashCode(proxy);
                            }
                            break;
                        case "equals":
                            if (argCount == 1) {
                                return proxy == args[0];
                            }
                            break;
                        default:
                            break;
                    }
                    for (Method m : impl.getClass().getDeclaredMethods()) {
                        if (m.getName().equals(method.getName())
                                && m.getParameterCount() == argCount) {
                            m.setAccessible(true);
                            try {
                                return m.invoke(impl, args);
                            } catch (InvocationTargetException e) {
                                throw e.getCause();
                            }
                        }
                    }
                    throw new UnsupportedOperationException(
                            type.getSimpleName() + "." + method.getName()
                                    + " is not faked");
                });
    }

    /**
     * Sets a generated id, which JPA would normally assign.
     *
     * @param target the entity
     * @param field  the id field's name
     * @param value  the id
     */
    public static void setId(final Object target, final String field,
                             final Object value) {
        try {
            Field f = target.getClass().getDeclaredField(field);
            f.setAccessible(true);
            f.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Backs {@code ReservationRepository}. */
    public static final class Reservations {

        private final Map<Long, Reservation> rows = new LinkedHashMap<>();
        private long nextId = 1;

        public Reservation save(final Reservation r) {
            if (r.getReservationId() == null) {
                setId(r, "reservationId", nextId++);
                r.onCreate();
            }
            rows.put(r.getReservationId(), r);
            return r;
        }

        public Optional<Reservation> findById(final Long id) {
            return Optional.ofNullable(rows.get(id));
        }

        public List<Reservation> findByBookerBookerId(final String bookerId) {
            return rows.values().stream()
                    .filter(r -> r.getBooker().getBookerId().equals(bookerId))
                    .toList();
        }

        public boolean existsBySpaceSpaceId(final Long spaceId) {
            return rows.values().stream()
                    .anyMatch(r -> r.getSpace().getSpaceId().equals(spaceId));
        }

        public boolean hasOverlap(final Long spaceId,
                                  final LocalDateTime start,
                                  final LocalDateTime end) {
            return hasOverlapExcluding(spaceId, start, end, null);
        }

        /** Same space, not cancelled, windows overlap (touching is fine). */
        public boolean hasOverlapExcluding(final Long spaceId,
                                           final LocalDateTime start,
                                           final LocalDateTime end,
                                           final Long excludeId) {
            return active(spaceId, start, end).stream()
                    .anyMatch(r -> !r.getReservationId().equals(excludeId));
        }

        public List<Reservation> findActiveReservationsInWindow(
                final Long spaceId, final LocalDateTime start,
                final LocalDateTime end) {
            return active(spaceId, start, end);
        }

        private List<Reservation> active(final Long spaceId,
                                         final LocalDateTime start,
                                         final LocalDateTime end) {
            return rows.values().stream()
                    .filter(r -> r.getSpace().getSpaceId().equals(spaceId))
                    .filter(r -> r.getStatus() != ReservationStatus.CANCELLED)
                    .filter(r -> r.getStartTime().isBefore(end)
                            && r.getEndTime().isAfter(start))
                    .toList();
        }
    }

    /** Backs {@code SpaceRepository}. */
    public static final class Spaces {

        private final Map<Long, Space> rows = new LinkedHashMap<>();
        private long nextId = 1;

        public Space save(final Space s) {
            if (s.getSpaceId() == null) {
                setId(s, "spaceId", nextId++);
            }
            rows.put(s.getSpaceId(), s);
            return s;
        }

        public Optional<Space> findById(final Long id) {
            return Optional.ofNullable(rows.get(id));
        }

        public Optional<Space> lockById(final Long id) {
            return findById(id);
        }

        public List<Space> findAll() {
            return new ArrayList<>(rows.values());
        }

        public List<Space> findByPlacePlaceId(final Long placeId) {
            return rows.values().stream()
                    .filter(s -> s.getPlace().getPlaceId().equals(placeId))
                    .toList();
        }

        public void delete(final Space s) {
            rows.remove(s.getSpaceId());
        }
    }

    /** Backs {@code PlaceRepository}. */
    public static final class Places {

        private final Map<Long, Place> rows = new LinkedHashMap<>();
        private long nextId = 1;

        public Place save(final Place p) {
            if (p.getPlaceId() == null) {
                setId(p, "placeId", nextId++);
            }
            rows.put(p.getPlaceId(), p);
            return p;
        }

        public Optional<Place> findById(final Long id) {
            return Optional.ofNullable(rows.get(id));
        }

        public Long findIdByName(final String name) {
            return rows.values().stream()
                    .filter(p -> p.getPlaceName().equals(name))
                    .map(Place::getPlaceId)
                    .findFirst()
                    .orElse(null);
        }
    }

    /** Backs {@code BookerRepository}. */
    public static final class Bookers {

        private final Map<String, Booker> rows = new LinkedHashMap<>();

        public Booker save(final Booker b) {
            rows.put(b.getBookerId(), b);
            return b;
        }

        public Optional<Booker> findById(final String id) {
            return Optional.ofNullable(rows.get(id));
        }

        public boolean existsById(final String id) {
            return rows.containsKey(id);
        }

        /**
         * Like the real repository: a new Booker (isNew) whose id is taken
         * is an insert with a duplicate key, so it fails instead of
         * overwriting the existing row.
         */
        public Booker saveAndFlush(final Booker b) {
            if (b.isNew() && rows.containsKey(b.getBookerId())) {
                throw new DataIntegrityViolationException(
                        "duplicate key: " + b.getBookerId());
            }
            return save(b);
        }
    }

    /** Backs {@code ClientRepository}. */
    public static final class Clients {

        private final Map<String, Client> rows = new LinkedHashMap<>();

        public Client save(final Client c) {
            rows.put(c.getClientId(), c);
            return c;
        }

        public Optional<Client> findById(final String id) {
            return Optional.ofNullable(rows.get(id));
        }

        public boolean existsById(final String id) {
            return id != null && rows.containsKey(id);
        }
    }
}
