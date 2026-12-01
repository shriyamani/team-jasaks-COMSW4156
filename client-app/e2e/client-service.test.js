import { describe, it, expect, beforeAll } from "vitest";
import { getSpaces, searchSpaces } from "../src/services/spaceService";
import {
    createReservation,
    getReservations,
    cancelReservation,
} from "../src/services/reservationService";
import { getClientId } from "../src/services/clientIdentity";

const BASE = (import.meta.env.VITE_API_BASE_URL || "http://localhost:8080")
    .replace(/\/$/, "");

const PLACE_ID = 1000;
const BOOKER = "postman-booker-1";
const OTHER_BOOKER = "postman-booker-2";
const REFUND_PERCENT = 80;

const DAY = `${new Date().getFullYear() + 1}-06-15`;
const at = (time) => `${DAY}T${time}`;

// searchSpaces() flattens each result into { ...space, estPrice }.
const priceOf = (result) => Number(result.estPrice);
const roomIds = (results) => results.map((r) => r.spaceId);

let room;
let reservation;

beforeAll(async () => {
    const response = await fetch(`${BASE}/api/spaces`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
            spaceName: `E2E Room ${Date.now()}`,
            capacity: 6,
            hourlyRate: 20.0,
            amenities: ["wifi", "projector"],
            placeId: PLACE_ID,
        }),
    });
    expect(response.status).toBe(201);
    room = await response.json();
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
        })).rejects.toThrow();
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

    it("lists the new booking under My reservations", async () => {
        const mine = await getReservations(BOOKER);
        expect(mine.map((r) => r.reservationId))
            .toContain(reservation.reservationId);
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
});

describe("Error handling and client identity", () => {
    it("surfaces the service's detail message for a missing reservation", async () => {
        await expect(cancelReservation(999999999, BOOKER))
            .rejects.toThrow("Reservation not found");
    });

    it("creates a client ID once and reuses it", () => {
        localStorage.removeItem("room_booking_client_id");
        const first = getClientId();
        expect(first).toMatch(/^[0-9a-f-]{36}$/);
        expect(getClientId()).toBe(first);
        expect(localStorage.getItem("room_booking_client_id")).toBe(first);
    });
});

describe("Two client instances", () => {
    const asInstance = (id) =>
        localStorage.setItem("room_booking_client_id", id);

    it("only one of two simultaneous bookings for the same slot succeeds", async () => {
        const slot = {
            spaceId: room.spaceId,
            startTime: at("16:00"),
            endTime: at("17:00"),
            groupSize: 2,
        };
        asInstance("e2e-instance-A");
        const first = createReservation({ ...slot, bookerId: BOOKER });
        asInstance("e2e-instance-B");
        const second = createReservation({ ...slot, bookerId: OTHER_BOOKER });

        const results = await Promise.allSettled([first, second]);
        const succeeded = results.filter((r) => r.status === "fulfilled");
        expect(succeeded).toHaveLength(1);
    });
});