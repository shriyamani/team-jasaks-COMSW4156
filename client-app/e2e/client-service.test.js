import { describe, it, expect, beforeAll, vi } from "vitest";
import { getSpaces, searchSpaces } from "../src/services/spaceService";
import {
    createReservation,
    getReservations,
    cancelReservation,
} from "../src/services/reservationService";
import { getClientId, setClientId } from "../src/services/clientIdentity";
import { registerClient, ensureClientId } from "../src/services/clientService";
import { registerBooker, getBooker } from "../src/services/bookerService";

const BASE = (import.meta.env.VITE_API_BASE_URL || "http://localhost:8080")
    .replace(/\/$/, "");
const API_KEY = import.meta.env.VITE_API_KEY;

// Place 1000 comes from postman/seed.sql (there is no endpoint to create places).
const PLACE_ID = 1000;
const REFUND_PERCENT = 80;

// Every run registers its own bookers, so runs never see each other's bookings.
const RUN = Date.now().toString(36);
const BOOKER = `e2e-booker-1-${RUN}`;
const OTHER_BOOKER = `e2e-booker-2-${RUN}`;
const UNKNOWN_BOOKER = `e2e-nobody-${RUN}`;

const CLIENT_ID_KEY = "room_booking_client_id";
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;

const DAY = `${new Date().getFullYear() + 1}-06-15`;
const at = (time) => `${DAY}T${time}`;

// searchSpaces() flattens each result into { ...space, estPrice }.
const priceOf = (result) => Number(result.estPrice);
const roomIds = (results) => results.map((r) => r.spaceId);

let room;         // a fresh space created for this run
let reservation;  // the booking made during the run
let clientA;      // registered client ID for simulated instance A
let clientB;      // registered client ID for simulated instance B

beforeAll(async () => {
    // Two registered client instances; A is the default for every request.
    clientA = (await registerClient("E2E Instance A")).clientId;
    clientB = (await registerClient("E2E Instance B")).clientId;
    setClientId(clientA);

    // Bookers sign up through the client, as a new user would.
    await registerBooker({ bookerId: BOOKER, name: "E2E Booker One" });
    await registerBooker({ bookerId: OTHER_BOOKER, name: "E2E Booker Two" });

    // Setup only: the client never creates spaces, so create a fresh room directly.
    const response = await fetch(`${BASE}/api/spaces`, {
        method: "POST",
        headers: {
            "Content-Type": "application/json",
            "X-Client-ID": clientA,
            ...(API_KEY ? { "X-API-Key": API_KEY } : {}),
        },
        body: JSON.stringify({
            spaceName: `E2E Room ${RUN}`,
            capacity: 6,
            hourlyRate: 20.0,
            amenities: ["wifi", "projector"],
            placeId: PLACE_ID,
        }),
    });
    expect(response.status).toBe(201);
    room = await response.json();
});

describe("Client registration", () => {
    it("registers once on first start and reuses the issued ID", async () => {
        localStorage.removeItem(CLIENT_ID_KEY);
        const first = await ensureClientId();
        expect(first).toMatch(UUID);
        expect(getClientId()).toBe(first);
        expect(await ensureClientId()).toBe(first); // no second registration
        setClientId(clientA);                       // restore for later tests
    });

    it("does not send a client ID header before it has one", async () => {
        localStorage.removeItem(CLIENT_ID_KEY);
        const spy = vi.spyOn(globalThis, "fetch");
        await registerClient("E2E No Header");
        const [, options] = spy.mock.calls.at(-1);
        expect(options.headers).not.toHaveProperty("X-Client-ID");
        spy.mockRestore();
        setClientId(clientA);
    });

    it("sends the registered client ID with every request", async () => {
        const spy = vi.spyOn(globalThis, "fetch");
        await getSpaces(PLACE_ID);
        const [, options] = spy.mock.calls.at(-1);
        expect(options.headers["X-Client-ID"]).toBe(clientA);
        spy.mockRestore();
    });

    it("gives two instances with the same name different IDs", async () => {
        const a = await registerClient("E2E Same Name");
        const b = await registerClient("E2E Same Name");
        expect(a.clientId).toMatch(UUID);
        expect(a.clientId).not.toBe(b.clientId);
    });

    it("rejects a client with a blank name", async () => {
        await expect(registerClient("   ")).rejects.toThrow();
    });
});

describe("Booker sign-up (Register Booker) and sign-in (Save User)", () => {
    it("finds a registered booker", async () => {
        expect(await getBooker(BOOKER))
            .toEqual({ bookerId: BOOKER, name: "E2E Booker One" });
    });

    it("refuses to register a booker ID that is already taken", async () => {
        await expect(registerBooker({ bookerId: BOOKER, name: "Impostor" }))
            .rejects.toThrow(`Booker already exists: ${BOOKER}`);
        expect((await getBooker(BOOKER)).name).toBe("E2E Booker One");
    });

    it("rejects a booker ID with characters the service doesn't allow", async () => {
        await expect(registerBooker({ bookerId: `bad id@${RUN}`, name: "Bad" }))
            .rejects.toThrow();
    });

    it("rejects a booker with a blank name", async () => {
        await expect(registerBooker({ bookerId: `e2e-noname-${RUN}`, name: " " }))
            .rejects.toThrow();
    });

    it("reports an unknown booker on sign-in", async () => {
        await expect(getBooker(UNKNOWN_BOOKER))
            .rejects.toThrow(`Booker not found: ${UNKNOWN_BOOKER}`);
    });

    it("shows only the service's message, not the raw error response", async () => {
        // The client shows error.message to the user, and App.jsx compares it
        // with "Booker not found" to clear a stale saved Booker ID.
        const error = await getBooker(UNKNOWN_BOOKER).catch((e) => e);
        expect(error.message).toBe(`Booker not found: ${UNKNOWN_BOOKER}`);
    });

    it("won't book a room for a booker who never registered", async () => {
        await expect(createReservation({
            bookerId: UNKNOWN_BOOKER,
            spaceId: room.spaceId,
            startTime: at("13:00"),
            endTime: at("14:00"),
            groupSize: 2,
        })).rejects.toThrow(/Booker not found/);
    });
});

describe("Spaces page", () => {
    it("loads all spaces, including the new room", async () => {
        const spaces = await getSpaces();
        expect(spaces.map((s) => s.spaceId)).toContain(room.spaceId);
    });

    it("filters spaces by place ID", async () => {
        const spaces = await getSpaces(PLACE_ID);
        expect(spaces.length).toBeGreaterThan(0);
        expect(spaces.every((s) => s.placeId === PLACE_ID)).toBe(true);
    });
});

describe("Search", () => {
    it("finds the room for a free window, with an estimated price", async () => {
        const results = await searchSpaces({
            placeName: room.placeName,
            startTime: at("10:00"),
            endTime: at("12:00"),
            minCapacity: 4,
            amenities: "projector",
        });
        const match = results.find((r) => r.spaceId === room.spaceId);
        expect(match).toBeDefined();
        expect(priceOf(match)).toBe(40); // 2 hours x $20
    });

    it("leaves the room out when the group is too big", async () => {
        const results = await searchSpaces({
            placeName: room.placeName,
            startTime: at("10:00"),
            endTime: at("12:00"),
            minCapacity: 7,
        });
        expect(roomIds(results)).not.toContain(room.spaceId);
    });

    it("works when the user types a place ID instead of a name", async () => {
        const [first] = await getSpaces(PLACE_ID);
        const results = await searchSpaces({
            placeName: first.placeName,
            startTime: at("10:00"),
            endTime: at("12:00"),
            minCapacity: 1,
        });
        expect(roomIds(results)).toContain(room.spaceId);
    });

    it("returns flat results with the space fields and a numeric price", async () => {
        const results = await searchSpaces({
            placeName: room.placeName,
            startTime: at("10:00"),
            endTime: at("12:00"),
            minCapacity: 1,
        });
        const match = results.find((r) => r.spaceId === room.spaceId);
        expect(match).toMatchObject({
            spaceId: room.spaceId,
            spaceName: room.spaceName,
            placeName: room.placeName,
            capacity: 6,
        });
        expect(Number.isFinite(priceOf(match))).toBe(true);
        expect(match).not.toHaveProperty("request");
    });

    it("leaves the room out when it lacks a requested amenity", async () => {
        const results = await searchSpaces({
            placeName: room.placeName,
            startTime: at("10:00"),
            endTime: at("12:00"),
            minCapacity: 1,
            amenities: "tv",
        });
        expect(roomIds(results)).not.toContain(room.spaceId);
    });

    it("returns an empty list, not an error, when no room is big enough", async () => {
        const results = await searchSpaces({
            placeName: room.placeName,
            startTime: at("10:00"),
            endTime: at("12:00"),
            minCapacity: 500,
        });
        expect(results).toEqual([]);
    });

    it("shows the service's message when search times are backwards", async () => {
        await expect(searchSpaces({
            placeName: room.placeName,
            startTime: at("12:00"),
            endTime: at("10:00"),
            minCapacity: 1,
        })).rejects.toThrow(/startTime must be before endTime/);
    });

    it("shows the service's message when searching outside opening hours", async () => {
        await expect(searchSpaces({
            placeName: room.placeName,
            startTime: at("06:00"),
            endTime: at("09:00"),
            minCapacity: 1,
        })).rejects.toThrow(/must be between/);
    });
});

describe("Booking, my reservations and cancelling", () => {
    it("books the room and gets a confirmed reservation", async () => {
        reservation = await createReservation({
            bookerId: BOOKER,
            spaceId: room.spaceId,
            startTime: at("10:00"),
            endTime: at("12:00"),
            groupSize: 4,
        });
        expect(reservation.status).toBe("CONFIRMED");
        expect(reservation.spaceId).toBe(room.spaceId);
        expect(Number(reservation.price)).toBe(40);
    });

    it("no longer offers the room for that window", async () => {
        const results = await searchSpaces({
            placeName: room.placeName,
            startTime: at("11:00"),
            endTime: at("12:00"),
            minCapacity: 1,
        });
        expect(roomIds(results)).not.toContain(room.spaceId);
    });

    it("rejects a double booking with a readable error", async () => {
        await expect(createReservation({
            bookerId: OTHER_BOOKER,
            spaceId: room.spaceId,
            startTime: at("11:00"),
            endTime: at("13:00"),
            groupSize: 2,
        })).rejects.toThrow(/already reserved/);
    });

    it("shows the service's message when times are invalid", async () => {
        await expect(createReservation({
            bookerId: BOOKER,
            spaceId: room.spaceId,
            startTime: at("15:00"),
            endTime: at("14:00"),
            groupSize: 2,
        })).rejects.toThrow(/endTime must be after startTime/);
    });

    it("lists only this run's booking under My reservations", async () => {
        // The booker was registered this run, so this is their only booking.
        const mine = await getReservations(BOOKER);
        expect(mine.map((r) => r.reservationId))
            .toEqual([reservation.reservationId]);
    });

    it("does not show the booking under another booker's reservations", async () => {
        const theirs = await getReservations(OTHER_BOOKER);
        expect(theirs.map((r) => r.reservationId))
            .not.toContain(reservation.reservationId);
    });

    it("refuses a cancellation from a different booker", async () => {
        await expect(cancelReservation(reservation.reservationId, OTHER_BOOKER))
            .rejects.toThrow();
    });

    it("cancels the booking and returns the refund", async () => {
        const result = await cancelReservation(reservation.reservationId, BOOKER);
        expect(result.status).toBe("CANCELLED");
        // More than 24 hours ahead, so the place's refund percentage applies.
        expect(Number(result.refundAmount)).toBe(40 * REFUND_PERCENT / 100);
        expect(result.refundExplanation).toContain(`${REFUND_PERCENT}%`);
    });

    it("refuses to cancel the same booking twice", async () => {
        await expect(cancelReservation(reservation.reservationId, BOOKER))
            .rejects.toThrow();
    });

    it("offers the room again once the booking is cancelled", async () => {
        const results = await searchSpaces({
            placeName: room.placeName,
            startTime: at("10:00"),
            endTime: at("12:00"),
            minCapacity: 1,
        });
        expect(roomIds(results)).toContain(room.spaceId);
    });

    it("surfaces the service's message for a missing reservation", async () => {
        await expect(cancelReservation(999999999, BOOKER))
            .rejects.toThrow("Reservation not found");
    });
});

describe("Two client instances", () => {
    it("only one of two simultaneous bookings for the same slot succeeds", async () => {
        const slot = {
            spaceId: room.spaceId,
            startTime: at("16:00"),
            endTime: at("17:00"),
            groupSize: 2,
        };
        // Each request picks up whichever client ID is stored when it starts.
        setClientId(clientA);
        const first = createReservation({ ...slot, bookerId: BOOKER });
        setClientId(clientB);
        const second = createReservation({ ...slot, bookerId: OTHER_BOOKER });

        const results = await Promise.allSettled([first, second]);
        setClientId(clientA);
        const succeeded = results.filter((r) => r.status === "fulfilled");
        expect(succeeded).toHaveLength(1);
    });
});

describe("Service tracks which client made each request", () => {
    // A free window on the run's room: nothing else in this file books 13:00-14:00.
    const slot = () => ({
        bookerId: OTHER_BOOKER,
        spaceId: room.spaceId,
        startTime: at("13:00"),
        endTime: at("14:00"),
        groupSize: 2,
    });

    it("rejects a reservation from a client ID that was never registered", async () => {
        // Raw fetch: the client's own apiRequest would register again and retry.
        const response = await fetch(`${BASE}/api/reservations`, {
            method: "POST",
            headers: {
                "Content-Type": "application/json",
                "X-Client-ID": "not-registered",
                ...(API_KEY ? { "X-API-Key": API_KEY } : {}),
            },
            body: JSON.stringify(slot()),
        });
        expect(response.status).toBe(401);
        expect((await response.json()).detail).toBe("Unknown client: not-registered");
    });

    it("records which client created a reservation", async () => {
        // Also shows the rejected request above booked nothing: the slot is still free.
        setClientId(clientA);
        const booked = await createReservation(slot());
        expect(booked.createdByClientId).toBe(clientA);
        await cancelReservation(booked.reservationId, OTHER_BOOKER);
    });

    it("registers again and retries when the saved client ID is unknown", async () => {
        const stale = `e2e-stale-${RUN}`;
        setClientId(stale);

        const booked = await createReservation(slot());

        const fresh = getClientId();
        expect(fresh).toMatch(UUID);
        expect(fresh).not.toBe(stale);
        expect(booked.createdByClientId).toBe(fresh);

        await cancelReservation(booked.reservationId, OTHER_BOOKER);
        setClientId(clientA);
    });
});
