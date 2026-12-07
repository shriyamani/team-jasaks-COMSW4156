# Space Management Tool #

COMSW4156 Advanced Software Engineering

**Group Members**: Alyssa King, Annie Wang, Janice Wong, Karin Novelia, Shobini Iyer, Shriya Mani

### Overview
This general-purpose space booking/reservation service will allow client programs to find, reserve, modify and cancel reservations for different spaces. The service is responsible for preventing overlapping reservations, checking that a space can accommodate the requested amount of people and ranking spaces based on a booker’s preferences, and optimally calculating reservation prices based on the space, duration, capacity, or pricing rules. It can also provide usage reports showing metrics like space utilization, space assignments, average reservation duration, peak booking time, and revenue for paid places. The service will maintain its own datastore of spaces, clients, and reservations.

### Changes from the proposal

Everything in the proposal's seven operations is implemented, with these differences:

| Proposal | What we built | Why |
|---|---|---|
| Search ranks spaces "based on a booker's preferences" | Search **filters** by place, time window, minimum capacity and amenities, and returns every matching space with its estimated price. It does not sort or score the results. | The filters already express the booker's requirements. A ranking needs a scoring rule (price? best fit of capacity?) that the proposal never defined, so we left ordering to the client. |
| Prices from "pricing rules" (space, duration, capacity) | One flat **hourly rate** per space, charged per minute of the booking (`hourlyRate × hours`, rounded to cents). | Simple, predictable pricing was enough for both client use cases; more rules (peak hours, group discounts) can be added in `ReservationService` without changing the API. |
| Search input is a **Place ID** | `GET /api/spaces/search` takes a **place name** (`placeName`). | Names are what a person types. Place names are unique in the database, so a name identifies one place. Our client turns a typed place ID into its name before searching. |
| Register/Update Space takes **operating hours** and a **cancellation policy** | Operating hours and the refund policy belong to the **Place**, shared by all its spaces. There is no endpoint to create places; they are loaded with SQL (see [Seeding test data](#seeding-test-data)). | Every room in a building has the same opening hours and refund rule, so storing them once per place avoids conflicting values between rooms. |
| Updating a space re-checks existing reservations and cancels those that no longer fit | `PUT /api/spaces/{spaceId}` updates the space only. Existing reservations are kept as booked. A space with any reservation cannot be **deleted** (`409`). | Cancelling people's bookings automatically as a side effect of an edit was confusing behavior; the client can list and cancel affected reservations itself. |
| Status `COMPLETED` for finished reservations | `COMPLETED` exists in `ReservationStatus` and is handled everywhere (it cannot be cancelled, and reports count it), but **nothing sets it** yet. A past reservation stays `CONFIRMED`; the rules about past bookings (no modifying or cancelling once started) compare the reservation's times with the current time instead. | Setting it would need a scheduled job; every rule that depends on it already works from the reservation times. |
| Two client programs (booking client and usage-report client) | One client, the **Room Booking Client** in `client-app/`. Its "My Usage" tab gives each booker their own spending and hours. The place-wide report is available through `GET /api/reports/spaces`, but no client shows it. | The assignment asks for one demoable client; we put our time into the booking client and its end-to-end tests. |

Added beyond the proposal: client instance registration and tracking (`POST /api/clients`, `X-Client-ID`), booker registration and lookup (`POST /api/bookers`, `GET /api/bookers/{bookerId}`), and an API key on the cloud service.

### Skeleton Code ###

This repository was bootstrapped using the website https://start.spring.io/.
Initializr is a tool that generates a SpringBoot project using the user provided
customizations. Users configure the build automation tool they want to use, the
project language, SpringBoot version, project metadata and any dependencies.

Customizations:
- **Project**: Maven
- **Language**: Java
- **SpringBoot**: 4.1.2
- **Java**: 17
- **Dependencies**: SpringWeb, Spring JPA, Validation, PostgreSQL Driver, H2 Database

### Database Setup ###
This project uses PostgreSQL when testing locally, and an in-memory H2 database when running tests.

#### Local Testing ####
When testing locally, a Docker Postgre SQL database is spun up and ensures each person has their own copy of the DB to test and modify, but the structure will be the same for each person.

| Situation | Database | Config file |
|---|---|---|
| Running the service (`mvn spring-boot:run`) | PostgreSQL 17 in Docker | `src/main/resources/application.properties` |
| Running tests (`mvn test`) | H2 (in memory) | `src/test/resources/application.properties` |

**Prerequisite:** [Docker Desktop](https://www.docker.com/products/docker-desktop/) installed and running.

**Start the database:**
```bash
docker compose up -d
```

**Run the service** (Hibernate creates or updates the tables from the entity classes on startup):
```bash
mvn spring-boot:run
```

**Other commands:**

| Command | What it does |
|---|---|
| `docker compose ps` | Check that the `jasaks-postgres` container is running |
| `docker compose stop` | Stop the database (data is kept) |
| `docker compose down -v` | Delete the database **and all its data**, for a clean reset |
| `docker exec -it jasaks-postgres psql -U jasaks -d jasaks` | Open a SQL prompt inside the database |

#### How `docker-compose.yaml` is configured

| Setting | Purpose |
|---|---|
| `services: postgres` | Defines a single container running the database. |
| `image: postgres:17` | Pins the Postgres version so everyone runs the same one. |
| `container_name: jasaks-postgres` | Gives the container a fixed name, so the same `docker` commands work on every machine. |
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | Create the `jasaks` database and login the first time the container starts. These must match `spring.datasource.*` in `src/main/resources/application.properties`. |
| `ports: "5433:5432"` | Maps port 5433 on local machine to Postgres's default port 5432 inside the container.|
| `volumes` (both blocks) | Keep the data when the container restarts. The top-level `volumes:` block declares a named storage area (`jasaks-data`); the one under the service attaches it to Postgres's data folder. |

The database connection settings in `application.properties` can be overridden with the `DB_URL`, `DB_USER` and `DB_PASSWORD` environment variables, e.g. to point at a cloud database instead.

### Tests (H2 in-memory database)

`mvn test` runs against **H2**, an in-memory database that starts with the tests and disappears when the tests finish.
Each test run starts with an empty database, creates the tables from the entity classes, and inserts whatever data that test needs.

## Data Model

Entities live in `src/main/java/com/jasaks/model/`. Each one maps to a database table, which Hibernate creates automatically from the class.

| Entity | Table | Key fields | Notes |
|---|---|---|---|
| `Place` | `places` | `placeId`, `placeName`, `timeZone`, `openTime`, `closeTime`, `refundHours`, `refundPercent` | A building or venue. Holds the operating hours and cancellation policy shared by all its spaces. |
| `Space` | `spaces` | `spaceId`, `place`, `spaceName`, `capacity`, `hourlyRate`, `amenities` | A bookable room inside a Place. Amenities are stored in a separate `space_amenities` table. |
| `Booker` | `bookers` | `bookerId`, `name` | Who a reservation is for. The `bookerId` is supplied by the client program, not generated. |
| `Client` | `clients` | `clientId`, `name` | A registered client program instance. The service generates `clientId` when the instance registers. |
| `Reservation` | `reservations` | `reservationId`, `booker`, `space`, `startTime`, `endTime`, `groupSize`, `price`, `status`, `createdAt`, `createdByClientId` | Links a Booker to a Space for a time window, and records which client instance created it. |

**Relationships:** a Place has many Spaces; a Space has many Reservations; a Booker has many Reservations. These are `@ManyToOne` links, stored as the foreign keys `place_id`, `space_id` and `booker_id`.

**Reservation status** (`ReservationStatus`): `CONFIRMED`, `COMPLETED` or `CANCELLED`. Cancelled reservations are kept rather than deleted, so reports keep the history.

### Time conventions
- `startTime`, `endTime`, `openTime` and `closeTime` are in the **place's local time zone** (`Place.timeZone`, e.g. `America/New_York`). Clients in other time zones must convert before calling the API.
- Any check against the current time uses the place's zone: `LocalDateTime.now(ZoneId.of(place.getTimeZone()))`, never the server's clock.
- `createdAt` is an `Instant`, an exact moment independent of time zone, and is set automatically when the reservation is first saved.
- Money (`hourlyRate`, `price`) is stored as `BigDecimal` with 2 decimal places.

## Repositories

Repositories live in `src/main/java/com/jasaks/repository/`. Each one extends Spring Data's `JpaRepository`, which provides `save`, `findById`, `findAll`, `existsById` and `deleteById` with no code. Spring generates the implementations at startup.

| Repository | Custom methods |
|---|---|
| `PlaceRepository` | none |
| `BookerRepository` | none |
| `SpaceRepository` | `findByPlace_PlaceId(placeId)`: all spaces in a place |
| `ReservationRepository` | `hasOverlap(spaceId, start, end)`: whether any non-cancelled reservation on the space overlaps the window. Used by Create and Search. |
| | `hasOverlapExcluding(spaceId, start, end, excludeId)`: the same check, ignoring one reservation. Used by Modify, so a reservation doesn't conflict with itself. |
| | `findByBookerBookerId(bookerId)`: all of a booker's reservations |
| | `findActiveReservationsInWindow(spaceId, start, end)`: non-cancelled reservations overlapping a window. Used by the space report. |
| | `existsBySpaceSpaceId(spaceId)`: whether a space has any reservations. Blocks deleting it. |

**Overlap rule:** two time ranges overlap when each one starts before the other ends (`existing.start < new.end AND existing.end > new.start`). Back-to-back bookings, such as 10:00–12:00 followed by 12:00–13:00, do **not** overlap.

## How Client Instances Are Told Apart

Many client instances can use the service at the same time (for example, two browsers running the client app, or the client app and Postman). The service tells them apart like this:

1. **Registration.** When a client instance starts for the first time, it calls `POST /api/clients` with a display name, e.g. `{"name": "Web client"}`. The service generates a unique `clientId` (a UUID), stores it in the `clients` table, and returns it with `201 Created`. The client keeps that ID (the web client stores it in the browser's local storage) and reuses it on every later run.
2. **The `X-Client-ID` header.** The client sends its `clientId` in an `X-Client-ID` header on every request.
3. **Request logging.** A servlet filter (`ClientRequestLoggingFilter`) writes one log line for every `/api/` request, with the client ID, method, path and response status, e.g. `client=8f3c… POST /api/reservations -> 201`. Requests without the header are logged as `client=none`. This lets us see which instance did what, and spot requests from instances that never registered.
4. **Recorded on reservations.** When a reservation is created, the service stores the caller's client ID in `createdByClientId`, and returns it in every `ReservationResponse`.
5. **Enforced on reservation changes.** Create, modify and cancel reservation require the header:
    - missing header → `400 Bad Request`
    - an ID that was never registered → `401 Unauthorized` with `"detail": "Unknown client: <id>"`

   Read-only endpoints (spaces, search, list reservations, report) and the booker endpoints do not require the header, but it is still logged when present.

**Client instances vs. bookers.** A client instance is a running copy of a client program. A booker is a person who makes reservations through it. One instance can serve many bookers, and one booker can use several instances, so the two IDs are tracked separately: `bookerId` says *whose* reservation it is, `createdByClientId` says *which program instance* made it.

## API Key

The cloud service only answers callers that know its API key. This is separate from the client ID above: the API key says a caller is allowed to use the service, and `X-Client-ID` says which client instance it is.

- Send the key in an `X-API-Key` header on every `/api/` request, including `POST /api/clients`.
- A missing or wrong key gets `401 Unauthorized` with `"detail": "Missing or invalid API key"`. The check (`ApiKeyFilter`) runs before anything else, so no endpoint logic runs without the key.
- The service reads the expected key from the `API_KEY` environment variable. On Cloud Run it comes from Secret Manager. The key is not in this repository; it is shared with the team directly.
- When `API_KEY` is not set, the check is off. This is the case for local runs (`mvn spring-boot:run`) and for the test suite, so the examples below work locally without the header. To try the check locally, start the service with `API_KEY=some-value mvn spring-boot:run`.

Example against the cloud service:
```bash
curl -H "X-API-Key: <api key>" "<service url>/api/spaces"
```

## Endpoints

The service runs on `http://localhost:8080` by default. All request and response bodies are JSON.

**Common conventions**
- **Times** use ISO-8601 local date-times with no offset (`YYYY-MM-DDTHH:mm`, e.g. `2026-12-01T10:00`). They are read in the **place's time zone** (see [Time conventions](#time-conventions)).
- **Error responses** use Spring's RFC 7807 Problem Details format (`spring.mvc.problemdetails.enabled=true`):
  ```json
  { "type": "about:blank", "title": "Not Found", "status": 404, "detail": "Space not found: 99", "instance": "/api/spaces/99" }
  ```
- **Client ID:** create, modify and cancel reservation require an `X-Client-ID` header holding a registered client ID (see [How Client Instances Are Told Apart](#how-client-instances-are-told-apart)). Missing → `400`, unregistered → `401`.
- **400 Bad Request** is also returned automatically by Spring for any endpoint when a path or query parameter has the wrong type (e.g. `/api/spaces/abc`), a required query parameter is missing, the JSON body is malformed, or a body field fails its validation annotation.

| # | Method | Path | Purpose |
|---|---|---|---|
| 1 | `GET` | `/api/spaces` | [List spaces](#1-list-spaces) |
| 2 | `GET` | `/api/spaces/{spaceId}` | [Get space by ID](#2-get-space-by-id) |
| 3 | `POST` | `/api/spaces` | [Create space](#3-create-space) |
| 4 | `PUT` | `/api/spaces/{spaceId}` | [Update space](#4-update-space) |
| 5 | `DELETE` | `/api/spaces/{spaceId}` | [Delete space](#5-delete-space) |
| 6 | `GET` | `/api/reservations` | [List user reservations](#6-list-user-reservations) |
| 7 | `POST` | `/api/reservations/{id}/cancel` | [Cancel reservation](#7-cancel-reservation) |
| 8 | `GET` | `/api/spaces/search` | [Search available spaces](#8-search-available-spaces) |
| 9 | `GET` | `/api/reports/spaces` | [Space utilization report](#9-space-utilization-report) |
| 10 | `POST` | `/api/reservations` | [Create reservation](#10-create-reservation) |
| 11 | `PATCH` | `/api/reservations/{reservationId}` | [Modify reservation](#11-modify-reservation) |
| 12 | `GET` | `/api/bookers/{bookerId}` | [Get booker by ID](#12-get-booker-by-id) |
| 13 | `POST` | `/api/bookers` | [Register booker](#13-register-booker) |
| 14 | `POST` | `/api/clients` | [Register client](#14-register-client) |

---

### 1. List Spaces

**Endpoint:** `GET /api/spaces`

- **Input:**
    - Optional query parameter: `placeId` (Long)
    - If omitted, returns all spaces.
    - If provided, returns only spaces belonging to that place.
- **Side effect:** None. The operation is read-only.
- **Output:** A JSON array of `SpaceResponse` objects, containing fields such as `spaceId`, `placeId`, `placeName`, `spaceName`, `capacity`, `hourlyRate`, and `amenities`.
- **Status codes:**
    - `200 OK`: Successfully retrieves the spaces.
    - `400 Bad Request`: An invalid `placeId` format.

**Example requests:**
```http
GET /api/spaces
GET /api/spaces?placeId=1
```

---

### 2. Get Space by ID

**Endpoint:** `GET /api/spaces/{spaceId}`

- **Input:**
    - Path parameter: `spaceId` (Long)
- **Side effect:** None. The operation is read-only.
- **Output:** A single `SpaceResponse` JSON object.
- **Status codes:**
    - `200 OK`: Space exists and is returned.
    - `404 Not Found`: No space exists with the specified ID.
    - `400 Bad Request`: The path parameter cannot be parsed as a Long.

---

### 3. Create Space

**Endpoint:** `POST /api/spaces`

- **Input:** JSON request body (`SpaceRequest`). Example:
  ```json
  {
    "placeId": 1,
    "spaceName": "Room A",
    "capacity": 8,
    "hourlyRate": 25.50,
    "amenities": ["wifi", "whiteboard"]
  }
  ```
- **Side effects:**
    - Looks up the associated place.
    - Creates a new Space associated with that place.
    - Saves the space to the database.
- **Output:** The created `SpaceResponse`, including its generated `spaceId` and associated place information.
- **Status codes:**
    - `201 Created`: Space successfully created.
    - `400 Bad Request`: Request payload is invalid, such as an empty name, nonpositive capacity, or negative hourly rate.
    - `404 Not Found`: The specified `placeId` does not exist.

---

### 4. Update Space

**Endpoint:** `PUT /api/spaces/{spaceId}`

- **Input:**
    - Path parameter: `spaceId` (Long)
    - JSON request body (`SpaceRequest`), containing `placeId`, `spaceName`, `capacity`, `hourlyRate`, and `amenities`.
- **Side effects:**
    - Looks up the existing space.
    - Looks up the new or existing associated place.
    - Replaces the space's place, name, capacity, hourly rate, and amenities.
    - Saves the updated space to the database.
- This is a **full replacement** of the fields represented in `SpaceRequest`, rather than a partial update.
- **Output:** The updated `SpaceResponse`.
- **Status codes:**
    - `200 OK`: Space successfully updated.
    - `400 Bad Request`: Invalid request payload or malformed ID.
    - `404 Not Found`: The space ID or referenced place ID does not exist.

---

### 5. Delete Space

**Endpoint:** `DELETE /api/spaces/{spaceId}`

- **Input:**
    - Path parameter: `spaceId` (Long)
- **Side effects:**
    - Looks up the space.
    - Checks whether any reservations reference that space.
    - If reservations exist, rejects the deletion.
    - Otherwise, deletes the space from the database.
- **Output:** No response body.
- **Status codes:**
    - `204 No Content`: Space successfully deleted.
    - `404 Not Found`: Space does not exist.
    - `409 Conflict`: Space has existing reservations and cannot be deleted.
    - `400 Bad Request`: Malformed `spaceId`.

---

### 6. List User Reservations

**Endpoint:** `GET /api/reservations`

- **Input** (query parameters):
    - `userId`: The ID of the booker whose reservations are being queried.
    - `startDate` (optional): Start of the date/time range.
    - `endDate` (optional): End of the date/time range.
    - `placeId` (optional): Filter reservations by the place ID.
    - `spaceId` (optional): Filter reservations by specific space ID.
- **Output:**
    - JSON array of `ReservationResponse` objects.
- **Side effect:** None. This is a read-only query operation.
- **Status codes:**
    - `200 OK`: Request succeeded. Returns matching reservations, or an empty list if no reservations match.
    - `400 Bad Request`: Returned if `userId` is missing, empty, or whitespace, or if `startDate` is chronologically after `endDate`, or if date parameters cannot be parsed as ISO-8601 timestamps.

**Example request:**
```http
GET /api/reservations?userId=B123&startDate=2026-12-01T00:00&endDate=2026-12-31T23:59&placeId=1
```

---

### 7. Cancel Reservation

**Endpoint:** `POST /api/reservations/{id}/cancel`

**Example query:** `POST /api/reservations/42/cancel?bookerId=B123` with header `X-Client-ID: <your client id>`

- **Input:**
    - `X-Client-ID`: the registered client instance's ID (String, request header, required)
    - `id`: the reservation ID (Long, path parameter)
    - `bookerId`: the ID of the booker who wants to cancel the reservation (String, query parameter)
- **Output:** On success, it returns a `CancellationResponse` containing:
    - `reservationId`: the ID of the reservation that was cancelled
    - `status`: the updated status of the reservation (`CANCELLED`)
    - `refundAmount`: the amount that was refunded to the user
    - `cancelledAt`: the time that the reservation was successfully cancelled
    - `refundExplanation`: explanation of how the refund was calculated
- **Side effects:**
    - Updates the reservation status from `CONFIRMED` to `CANCELLED`.
    - Records the cancellation timestamp and stores the calculated refund amount.
    - Saves the updated reservation to the database.
- **Status codes:**
    - `200 OK`: Reservation was cancelled successfully.
    - `400 Bad Request`: The `X-Client-ID` header is missing.
    - `401 Unauthorized`: The `X-Client-ID` header is not a registered client ID.
    - `403 Forbidden`: `bookerId` of the reservation doesn't match the ID of the user trying to cancel the reservation.
    - `404 Not Found`: Reservation doesn't exist.
    - `409 Conflict`: Reservation has already been cancelled, isn't confirmed, or has already started.

---

### 8. Search Available Spaces

**Endpoint:** `GET /api/spaces/search`

- **Input** (query parameters):
    - `placeName`: name of the place to search for spaces in (String)
    - `startTime`: start time for desired reservation (String in `YYYY-MM-DDTHH:mm` format)
    - `endTime`: end time for desired reservation (String in `YYYY-MM-DDTHH:mm` format)
    - `minCapacity`: minimum number of people the space must hold (Integer)
    - `amenities` (optional): amenities the space must have (repeatable, e.g. `amenities=wifi&amenities=projector`)
- **Output:**
    - List of `SpaceSearchResponse`s
        - A `SpaceSearchResponse` contains a `SpaceResponse` and estimated price.
        - A `SpaceResponse` includes the requested space's `spaceId`, `placeId`, `placeName`, `spaceName`, `capacity`, `hourlyRate` and `amenities`.
- **Side effects:**
    - The endpoint does not alter anything in the databases, only retrieves information.
- **Status codes:**
    - `200 OK`: Returns list of matching spaces, or empty list if no matching spaces were found.
    - `400 Bad Request`: Returned when given `startTime` is after given `endTime`.
    - `422 Unprocessable Content`: Returned when reservation duration (between `startTime` and `endTime`) is more than 24 hours, or when given `startTime` and `endTime` are outside of given place's operating hours.

**Example request:**
```http
GET /api/spaces/search?placeName=Butler%20Library&startTime=2026-12-01T10:00&endTime=2026-12-01T12:00&minCapacity=4&amenities=wifi
```

---

### 9. Space Utilization Report

**Endpoint:** `GET /api/reports/spaces`

- **Input** (query parameters):
    - `placeId`: The ID of the place to generate metrics for.
    - `startDate`: Start of the evaluation period.
    - `endDate`: End of the evaluation period.
    - `spaceId` (optional): Specific space ID within the place. If omitted, generates metrics across all spaces belonging to the place.
- **Output:**
    - JSON `SpaceReportResponse` object.
- **Side effect:** None. This is a read-only metric aggregation and analytical computation.
- **Status codes:**
    - `200 OK`: Report generated successfully.
    - `400 Bad Request`: Returned if `placeId`, `startDate`, or `endDate` is missing; if `startDate` is not strictly before `endDate`; if date formats are invalid; or if the specified `spaceId` does not belong to `placeId`.
    - `404 Not Found`: Returned if `placeId` does not exist in the datastore, or if an explicitly provided `spaceId` does not exist.

**Example request:**
```http
GET /api/reports/spaces?placeId=1&startDate=2026-12-01T00:00&endDate=2026-12-08T00:00
```

---

### 10. Create Reservation

**Endpoint:** `POST /api/reservations`

- **Input:** `X-Client-ID` request header (the registered client instance's ID, required), plus a JSON request body
    - `bookerId`: the booker making the reservation (String, required)
    - `spaceId`: the space to reserve (Long, required)
    - `startTime`: start of the reservation (String in `YYYY-MM-DDTHH:mm` format, required)
    - `endTime`: end of the reservation (String in `YYYY-MM-DDTHH:mm` format, required)
    - `groupSize`: number of people attending (Integer, required, must be positive)
- **Output:** JSON `ReservationResponse` object, including the confirmation ID (`reservationId`), status (`CONFIRMED`) and computed price. Also returns `bookerId`, `spaceId`, `spaceName`, `createdAt`, `startTime`, `endTime`, `groupSize` and `createdByClientId` (the client instance that created it; `null` for reservations made before this was recorded).
- **Side effects:** Inserts a new reservation row with status `CONFIRMED`, `refundAmount` 0 and `createdByClientId` set to the caller's client ID.
- **Status codes:**
    - `201 Created`: Reservation confirmed; the response body carries the confirmation ID and price.
    - `400 Bad Request`: A required field is missing or unparseable; `groupSize` is not positive; `endTime` is not after `startTime`; `groupSize` exceeds the space's capacity; or the `X-Client-ID` header is missing.
    - `401 Unauthorized`: The `X-Client-ID` header is not a registered client ID.
    - `404 Not Found`: `bookerId` does not exist, or `spaceId` does not exist.
    - `409 Conflict`: Another non-cancelled reservation on that space overlaps the requested period.
    - `422 Unprocessable Content`: `startTime` is in the past, or the window falls outside the place's operating hours or spans more than one calendar day.

---

### 11. Modify Reservation

**Endpoint:** `PATCH /api/reservations/{reservationId}`

- **Input:** `reservationId` in the path (Long), the `X-Client-ID` request header (the registered client instance's ID, required), plus a JSON request body
    - `bookerId`: the booker who owns the reservation (String, required)
    - `spaceId`: new space (Long, optional)
    - `startTime`: new start time (String in `YYYY-MM-DDTHH:mm` format, optional)
    - `endTime`: new end time (String in `YYYY-MM-DDTHH:mm` format, optional)
    - `groupSize`: new group size (Integer, optional, must be positive if present)
- **Output:** JSON `ReservationResponse` object with the updated fields and the recalculated price. Same shape as the create endpoint.
- **Side effects:** Updates the reservation's space, time window, group size and price in place. Status is unchanged.
- **Status codes:**
    - `200 OK`: Reservation updated; the response body carries the new price.
    - `400 Bad Request`: `bookerId` is missing; `groupSize` is not positive; the resulting `endTime` is not after `startTime`; the resulting `groupSize` exceeds the space's capacity; or the `X-Client-ID` header is missing.
    - `401 Unauthorized`: The `X-Client-ID` header is not a registered client ID.
    - `403 Forbidden`: The given `bookerId` is not the booker who holds the reservation.
    - `404 Not Found`: `reservationId` does not exist, `bookerId` does not exist, or an explicitly provided `spaceId` does not exist.
    - `409 Conflict`: The reservation has been cancelled, or has already started, or the new window overlaps another non-cancelled reservation on that space.
    - `422 Unprocessable Content`: The resulting `startTime` is in the past, or the resulting window falls outside the place's operating hours or spans more than one calendar day.

---

### 12. Get Booker by ID

**Endpoint:** `GET /api/bookers/{bookerId}`

- **Input:**
    - Path parameter: `bookerId` (String, case-sensitive)
- **Side effect:** None. The operation is read-only.
- **Output:** JSON `BookerResponse` object containing `bookerId` and `name`.
- **Status codes:**
    - `200 OK`: Booker exists and is returned.
    - `404 Not Found`: No booker exists with the specified ID.

---

### 13. Register Booker

**Endpoint:** `POST /api/bookers`

- **Input:** JSON request body (`BookerRequest`). Example:
  ```json
  {
    "bookerId": "B123",
    "name": "Alex Lee"
  }
  ```
    - `bookerId`: required, non-blank, max 64 characters, matching `[A-Za-z0-9._-]+`
    - `name`: required, non-blank, max 100 characters
- **Side effects:** Inserts a new booker row in the `bookers` table.
- **Output:** The created `BookerResponse` (`bookerId` and `name`).
- **Status codes:**
    - `201 Created`: Booker successfully registered.
    - `400 Bad Request`: Missing, blank, over-length, or invalidly formatted `bookerId` or `name`, or malformed JSON.
    - `409 Conflict`: A booker with the same `bookerId` already exists.
    - `415 Unsupported Media Type`: Request `Content-Type` is not `application/json`.

---

### 14. Register Client

**Endpoint:** `POST /api/clients`

- **Input:** JSON request body (`ClientRequest`). Example:
  ```json
  {
    "name": "SpaceBook Web Client"
  }
  ```
    - `name`: required, non-blank, max 100 characters
- **Side effects:** Generates a UUID `clientId` and `createdAt` timestamp and inserts a new client row in the `clients` table.
- **Output:** JSON `ClientResponse` containing `clientId`, `name`, and `createdAt`.
- **Status codes:**
    - `201 Created`: Client instance successfully registered.
    - `400 Bad Request`: Missing, blank, or over-length `name`, or malformed JSON.
    - `415 Unsupported Media Type`: Request `Content-Type` is not `application/json`.

## Required Order of Calls

1. **Places must exist first.** The API has no endpoint for creating places in this iteration, so add them straight into the database before calling anything else (see [Seeding test data](#seeding-test-data)). Bookers can either be seeded or registered via `POST /api/bookers`.
2. **Create a space before using it.** Search, Create Reservation and the report all need a space to exist. `POST /api/spaces` must come before any reservation on that space.
3. **Register a client before changing reservations.** Call `POST /api/clients` once per client instance and send the returned `clientId` as `X-Client-ID` on create, modify and cancel.
4. **Create a reservation before modifying or cancelling it.** `PATCH /api/reservations/{id}` and `POST /api/reservations/{id}/cancel` need the `reservationId` returned by `POST /api/reservations`.
5. **Never modify a reservation after cancelling it.** A cancelled reservation cannot be modified or cancelled again (`409 Conflict`). Create a new reservation instead.
6. **Never modify or cancel a reservation after it has started.** Both return `409 Conflict` once the start time has passed in the place's time zone.
7. **A space cannot be deleted once it has any reservation**, even a cancelled one (`409 Conflict`). Delete a space only before anything has been booked in it.
8. Read-only endpoints (List Spaces, Get Space, Search, List Reservations, Report) can be called in any order and any number of times.

### Seeding test data

Open a SQL prompt with `docker exec -it jasaks-postgres psql -U jasaks -d jasaks` after starting the service once (so Hibernate creates the tables), then run:

```sql
INSERT INTO places (place_name, time_zone, open_time, close_time, refund_hours, refund_percent)
VALUES ('Butler Library', 'America/New_York', '08:00', '22:00', 24, 80);

INSERT INTO bookers (booker_id, name) VALUES ('B123', 'Alex Lee'), ('B456', 'Sam Park');
```

## Example Usage Scenarios

These assume the seed data above (place `1`, "Butler Library", open 08:00–22:00, 80% refund if cancelled 24+ hours ahead) and dates in the future.

### Valid scenario 1: Register a space, find it, book it, change it, cancel it

0. **Register this client instance** and keep its ID for the reservation calls.
   ```bash
   CLIENT_ID=$(curl -s -X POST localhost:8080/api/clients -H "Content-Type: application/json" \
     -d '{"name":"curl"}' | sed -E 's/.*"clientId":"([^"]+)".*/\1/')
   echo $CLIENT_ID
   ```
   → `201 Created` with a generated `"clientId"`.
1. **Create a space.**
   ```bash
   curl -X POST localhost:8080/api/spaces -H "Content-Type: application/json" \
     -d '{"placeId":1,"spaceName":"Room A","capacity":8,"hourlyRate":25.50,"amenities":["wifi","whiteboard"]}'
   ```
   → `201 Created` with `"spaceId": 1`.
2. **Search for an available room** for 4 people with wifi.
   ```bash
   curl "localhost:8080/api/spaces/search?placeName=Butler%20Library&startTime=2026-12-01T10:00&endTime=2026-12-01T12:00&minCapacity=4&amenities=wifi"
   ```
   → `200 OK`, Room A with `"estPrice": 51.00`.
3. **Book it.**
   ```bash
   curl -X POST localhost:8080/api/reservations -H "X-Client-ID: $CLIENT_ID" -H "Content-Type: application/json" \
     -d '{"bookerId":"B123","spaceId":1,"startTime":"2026-12-01T10:00","endTime":"2026-12-01T12:00","groupSize":4}'
   ```
   → `201 Created`, `"reservationId": 1`, `"status": "CONFIRMED"`, `"price": 51.00`, `"createdByClientId"` equal to `$CLIENT_ID`.
4. **Extend it by an hour.**
   ```bash
   curl -X PATCH localhost:8080/api/reservations/1 -H "X-Client-ID: $CLIENT_ID" -H "Content-Type: application/json" \
     -d '{"bookerId":"B123","endTime":"2026-12-01T13:00"}'
   ```
   → `200 OK`, `"price": 76.50`.
5. **Search the same window again.** Room A is no longer returned, because it is booked.
6. **Cancel it** more than 24 hours ahead.
   ```bash
   curl -X POST "localhost:8080/api/reservations/1/cancel?bookerId=B123" -H "X-Client-ID: $CLIENT_ID"
   ```
   → `200 OK`, `"status": "CANCELLED"`, `"refundAmount": 61.20` (80% of 76.50).

### Valid scenario 2: Review a booker's history and a place's usage

1. Book Room A for `B123` on two different days (as in step 3 above).
2. **List that booker's December reservations:**
   ```bash
   curl "localhost:8080/api/reservations?userId=B123&startDate=2026-12-01T00:00&endDate=2026-12-31T23:59"
   ```
   → `200 OK` with both reservations.
3. **Generate the place's report for December:**
   ```bash
   curl "localhost:8080/api/reports/spaces?placeId=1&startDate=2026-12-01T00:00&endDate=2027-01-01T00:00"
   ```
   → `200 OK` with Room A's total reservations, booked hours, utilization, peak hour/date and revenue.

### Invalid usage scenarios

| What the client tries | Request | Result | Why |
|---|---|---|---|
| Double-book a room | Book Room A 11:00–13:00 while a 10:00–12:00 booking exists | `409 Conflict` | The service rejects overlapping non-cancelled reservations. (Back-to-back bookings like 12:00–13:00 are allowed.) |

| Squeeze too many people in | Book Room A (capacity 8) with `"groupSize": 20` | `400 Bad Request` | Group size cannot exceed the space's capacity. |
| Book outside opening hours | Book 21:00–23:00 at a place that closes at 22:00 | `422 Unprocessable Content` | Reservations must fall inside the place's operating hours. |
| Book an overnight slot | `startTime` 2026-12-01T20:00, `endTime` 2026-12-02T09:00 | `422 Unprocessable Content` | A reservation must fall within one calendar day. |
| Book in the past | `startTime` earlier than now (place time zone) | `422 Unprocessable Content` | Past time slots cannot be reserved. |
| Reverse the time window | `startTime` 12:00, `endTime` 10:00 | `400 Bad Request` | `endTime` must be after `startTime` (same for Search). |
| Cancel someone else's booking | `POST /api/reservations/1/cancel?bookerId=B456` on B123's reservation | `403 Forbidden` | Only the booker who holds a reservation can cancel or modify it. |
| Cancel twice | Cancel reservation 1, then cancel it again | `409 Conflict` | Only `CONFIRMED` reservations can be cancelled. |
| Modify a cancelled booking | `PATCH /api/reservations/1` after cancelling it | `409 Conflict` | Cancelled reservations are final. |
| Book without identifying the client | `POST /api/reservations` with no `X-Client-ID` header | `400 Bad Request` | Reservation changes must say which client instance sent them. |
| Book from an unregistered client | `X-Client-ID: not-registered` | `401 Unauthorized` | The client ID must come from `POST /api/clients`. |
| Book for an unknown booker | `"bookerId": "NOBODY"` | `404 Not Found` | The booker must already exist. |
| Delete a space that has bookings | `DELETE /api/spaces/1` after any reservation on it | `409 Conflict` | Deleting it would orphan reservation history used by reports. |
| Create a free-for-negative space | `"hourlyRate": -5` or `"capacity": 0` | `400 Bad Request` | Bean Validation rejects the body. |
| Report with a mismatched space | `placeId=1&spaceId=7` where space 7 is in place 2 | `400 Bad Request` | The space must belong to the place. |
| List reservations with no user | `GET /api/reservations?userId=%20` | `400 Bad Request` | `userId` cannot be blank. |

## End-to-End Client/Service Testing

The end-to-end tests check the API features that a client program depends on: listing and searching spaces,
making reservation bookings, listing and cancelling reservations, and two client instances using the service 
at once. The tests run the client's own service modules (`client-app/src/services/`) against our running API
service.

### Automated Testing (`client-app/e2e/`):
**LOCAL**:
1. Start the service in Terminal 1.
    ```
    docker compose down -v
    docker compose up -d
   
    mvn spring-boot:run
    ```
2. Load `postman/seed.sql` locally in Terminal 2.
    ```
    docker exec -i jasaks-postgres psql -U jasaks -d jasaks < postman/seed.sql
    ```
3. Install the client's dependencies and run the tests in Terminal 2:
    ```
    cd client-app && npm install
   
    npm run test:e2e
    ```

**CLOUD SERVICE** (no local service needed; the cloud database already has the seed data):
1. Make sure the cloud database is running. This needs the `gcloud` CLI with access to the team's GCP
   project; otherwise ask a teammate to start it.
    ```
    gcloud sql instances patch jasaks-pg --activation-policy=ALWAYS --project jasaks-4156-9a0bbf
    ```
   Starting takes a few minutes. It's ready when this shows `RUNNABLE  ALWAYS`:
    ```
    gcloud sql instances describe jasaks-pg --project jasaks-4156-9a0bbf --format='value(state,settings.activationPolicy)'
    ```
2. Install the client's dependencies and run the tests against the cloud URL:
    ```
    cd client-app && npm install
   
    VITE_API_BASE_URL=https://jasaks-api-371247950821.us-east1.run.app VITE_API_KEY=<api key> npm run test:e2e
    ```
   The first request after the service has been idle can take several seconds.
3. Stop the database when you're done, to save credits:
    ```
    gcloud sql instances patch jasaks-pg --activation-policy=NEVER --project jasaks-4156-9a0bbf
    ```

Each run registers its own two client instances (`POST /api/clients`) and its own bookers
(`POST /api/bookers`) through the client's service functions, and creates a new space named
`E2E Room <run>` in place 1000, so no testing run ever interferes with another. The seed data
(`postman/seed.sql`) is only needed for place 1000.

**Manual E2E Testing**: follow [client-app/e2e/CHECKLIST.md](client-app/e2e/CHECKLIST.md) and record each run in its run log. \
*Before a manual run, clear `room_booking_client_id` and `booker_id` from the browser's Local Storage.*

## Build and Run

**Prerequisites:** Java 17, [Maven](https://maven.apache.org/install.html) 3.9 or later, and [Docker Desktop](https://www.docker.com/products/docker-desktop/).

1. **Clone the repo:**
   ```bash
   git clone https://github.com/shriyamani/team-jasaks-COMSW4156.git
   cd team-jasaks-COMSW4156
   ```
2. **Start the database:**
   ```bash
   docker compose up -d
   ```
3. **Build** (compiles, runs the tests, and packages a jar into `target/`):
   ```bash
   mvn clean package
   ```
4. **Run the service** on `http://localhost:8080`:
   ```bash
   mvn spring-boot:run
   ```

**Configuration files**

| File | Purpose |
|---|---|
| `pom.xml` | Maven build: dependencies, JaCoCo, Checkstyle, and PMD plugin configuration |
| `.github/workflows/ci.yml` | GitHub Actions CI workflow (runs tests, Checkstyle, and PMD on every push) |
| `src/main/resources/application.properties` | Runtime config (PostgreSQL connection, JPA settings) |
| `src/test/resources/application.properties` | Test config (H2 in-memory database) |
| `docker-compose.yaml` | Local PostgreSQL container |
| `checkstyle.xml` | Checkstyle ruleset |
| `Dockerfile` | Container image for the cloud deployment |
| `deploy.sh` | Builds and deploys the service to Google Cloud |

### Continuous Integration (CI)

Every push triggers [`.github/workflows/ci.yml`](.github/workflows/ci.yml) on `ubuntu-latest` with JDK 17:
1. `./mvnw -B clean test` — runs the full test suite (unit, API/controller, class, internal integration, and Testcontainers external integration tests) and generates the JaCoCo coverage report.
2. `./mvnw -B checkstyle:check` — enforces `checkstyle.xml` on the service code in `src/main/java`.
3. `./mvnw -B pmd:pmd pmd:check` — runs PMD static analysis (`bestpractices`, `errorprone`, `performance`) and fails on any violation.
4. Uploads `target/site/jacoco/` and `target/reports/pmd.html` as workflow artifacts.

**To build and test through CI:** push any branch (or open a pull request) and open the run under the repository's **Actions** tab. Each step's log is shown there, and the JaCoCo and PMD reports can be downloaded from the run's **Artifacts** section.

#### CI report for the tagged release

[`reports/ci/run-57/`](reports/ci/run-57/) is the CI run for the final code: run **#57** on commit `eaf0c4d` (`main`). Tag `v2.0` differs from that commit only in `reports/` and `README.md`.

| File | Contents |
|---|---|
| [`ci-summary.png`](reports/ci/run-57/ci-summary.png) | Screenshot of the run with every step passing |
| [`ci-full-log.txt`](reports/ci/run-57/ci-full-log.txt) | Full log of the CI job |
| [`tests.txt`](reports/ci/run-57/tests.txt) | Test step: **504 tests, 0 failures, 0 errors** |
| [`checkstyle.txt`](reports/ci/run-57/checkstyle.txt) | Checkstyle step: **0 violations** |
| [`pmd.txt`](reports/ci/run-57/pmd.txt) and [`pmd/pmd.html`](reports/ci/run-57/pmd/pmd.html) | PMD step and report: **no problems found** |
| [`jacoco/jacoco.csv`](reports/ci/run-57/jacoco/jacoco.csv) | JaCoCo coverage from CI: **90.8% branch coverage** |

## Cloud Deployment (GCP)

The service is deployed on Google Cloud. The service URL and GCP project ID are shared with the team directly rather than published here.

The first request after the service has been idle takes several seconds while a new instance starts.

The cloud database is loaded with `postman/seed.sql`, so place `1000` and bookers `postman-booker-1` and `postman-booker-2` exist. To run the Postman collection against the cloud instance, replace `http://localhost:8080` with the service URL and set the collection's `apiKey` variable to the API key (see [API Key](#api-key)).

### Architecture

| Piece | GCP service | Notes |
|---|---|---|
| Application | Cloud Run (`jasaks-api`, `us-east1`) | Runs the image built from `Dockerfile`. Scales to zero when idle, at most 2 instances. Publicly reachable, but every request must carry the API key (see [API Key](#api-key)). |
| Database | Cloud SQL, PostgreSQL 17 (`jasaks-pg`) | Smallest tier (`db-f1-micro`). Reached from Cloud Run over a private network address. |
| Database password | Secret Manager (`jasaks-db-password`) | Generated at setup; never stored in the repo. |
| API key | Secret Manager (`jasaks-api-key`) | Generated at setup; never stored in the repo. |
| Images | Artifact Registry (`jasaks`) | Each image is tagged with the Git commit it was built from. |

The application code is the same as for local runs. Cloud Run sets the `DB_URL`, `DB_USER` and `DB_PASSWORD` environment variables that `application.properties` already reads, and the `API_KEY` variable that switches on the API key check.

### Useful commands

| Command | Purpose |
|---|---|
| `gcloud run services logs read jasaks-api --region us-east1 --project <project-id>` | View application logs |
| `gcloud sql instances patch jasaks-pg --activation-policy=NEVER --project <project-id>` | Stop the database to save credits (the API returns errors while it is stopped) |
| `gcloud sql instances patch jasaks-pg --activation-policy=ALWAYS --project <project-id>` | Start the database again |

## Testing

### Unit and controller tests

**Testing frameworks used:**
- JUnit 5 (JUnit Jupiter): test runner
- Spring Boot Test: `@SpringBootTest` for full-context tests
- Spring MockMvc: controller/HTTP layer testing
- Hamcrest: assertions such as `hasSize` (pulled in transitively by Spring Test)

**Mocking framework used:**
- Mockito (JUnit 5 integration): mocks repositories in the service unit tests

All of these come from `spring-boot-starter-test` in `pom.xml`. Most tests run against H2, configured in `src/test/resources/application.properties`. The external integration tests (`@Tag("external")`) start a real PostgreSQL database with **Testcontainers**, so **Docker must be running** for the full `mvn clean test`. CI's `ubuntu-latest` runner has Docker, so they run there too.

| Test suite | Location | What it covers |
|---|---|---|
| Service unit tests | `src/test/java/com/jasaks/service/*ServiceTest.java` | Unit tests with Mockito mocks for `ReservationService`, `ReportService`, `SpaceService`, `BookerService`, and `ClientService` |
| Controller & API tests | `src/test/java/com/jasaks/controller/` | Endpoint, filter, and boundary tests (`Space*`, `Reservation*`, `Report*`, `Booker*`, `Client*`, `ApiKeyFilterTests`, `ClientRequestLoggingFilterTests`) |
| Class tests (`@Tag("class")`) | `src/test/java/com/jasaks/model/*ClassTest.java`, `src/test/java/com/jasaks/service/*ClassTest.java` | Multi-unit class lifecycle and state tests using in-memory repositories |
| Internal integration (`@Tag("integration")`) | `src/test/java/com/jasaks/integration/internal/` | Cross-service flows, service-repository queries, and MVC/ProblemDetail serialization on H2 |
| External integration (`@Tag("external")`) | `src/test/java/com/jasaks/integration/external/` | PostgreSQL repository queries and concurrency tests using Testcontainers |

Equivalence partitions and test mappings are documented in:
- [`UNIT_TESTS.md`](UNIT_TESTS.md) (service unit tests)
- [`API_TESTS.md`](API_TESTS.md) (API endpoints, multiple clients, and persistent data)
- [`CLASS_TESTS.md`](CLASS_TESTS.md) (class, internal integration, and external integration tests)

**Run all tests (push-button), from the root directory:**
```bash
mvn clean test
```

### API tests

API tests use **Postman**, and run from the command line with **Newman** (Postman's CLI runner).

| File | Purpose |
|---|---|
| `postman/jasaks.postman_collection.json` | Postman collection: 46 requests with 69 assertions covering 12 of the 14 endpoints (every endpoint except the two booker endpoints, which `BookerApiTest` covers), including their error codes. The first request registers a client; every later request sends its `X-Client-ID` |
| `postman/seed.sql` | Test place and bookers the collection depends on |

The requests are grouped into folders by endpoint and must run in order, because later requests reuse IDs saved by earlier ones (e.g. `spaceId`, `reservationId`). Each run creates a new space, so the collection can be run repeatedly against the same database.

**To run the API tests**, from the root directory:

1. Start the database and the service:
   ```bash
   docker compose up -d
   mvn spring-boot:run
   ```
2. In a second terminal, load the test data (safe to run more than once):
   ```bash
   docker exec -i jasaks-postgres psql -U jasaks -d jasaks < postman/seed.sql
   ```
3. Run the collection (requires Node.js):
   ```bash
   npx newman run postman/jasaks.postman_collection.json
   ```

To run it in the Postman app instead, import `postman/jasaks.postman_collection.json` and use **Run collection**.

If reservation requests return `500` with `column "refund_amount" ... does not exist`, the local database was created by an older version of the schema. Reset it with `docker compose down -v` (this deletes local data), then repeat the steps above.

### Test coverage

Coverage is measured with **JaCoCo 0.8.14**, configured in `pom.xml` to attach during tests and write a report in the `test` phase.

Run from the root of the repository
```bash
mvn clean test
open target/site/jacoco/index.html
```

Current results (**504 tests, 0 failures**): **90.83% branch coverage** (198/218 branches) and **98.48% instruction coverage** (2722/2764 instructions) across 35 classes.

The raw JaCoCo report from the latest run, with coverage counts for every class, is committed at [`reports/jacoco.csv`](reports/jacoco.csv). The same numbers from the CI run for the tagged release are in [`reports/ci/run-57/jacoco/jacoco.csv`](reports/ci/run-57/jacoco/jacoco.csv) (see [CI report for the tagged release](#ci-report-for-the-tagged-release)).

![Test run: 504 tests, 0 failures](reports/tests-passing.png)

![JaCoCo coverage summary: 90% branch coverage](reports/coverage.png)

## Style Checking

We use **Checkstyle** with a custom ruleset in `checkstyle.xml`, based on Sun's `sun_checks.xml` (80-character lines, Javadoc on every class and method, no unused imports). It checks the service code in `src/main/java`; test code is not checked, which is the Maven Checkstyle plugin's default.

**From the root directory, run:**
```bash
mvn checkstyle:check
```
![Checkstyle run: 0 violations](reports/checkstyle-clean.png)

The latest run reports **0 violations**. The full report is committed at [`reports/checkstyle-result.xml`](reports/checkstyle-result.xml).

## Static Analysis

We use **PMD** as our static bug finder, with the `bestpractices`, `errorprone` and `performance` rule sets configured in `pom.xml`. It runs in CI and fails the build on any violation.

**From the root directory, run:**
```bash
mvn pmd:pmd pmd:check
```

The first run found 4 violations, which we fixed. The run after the fixes finds none.

| Report | Violations |
|---|---|
| [`reports/static-analysis/pmd-before-2026-12-01.html`](reports/static-analysis/pmd-before-2026-12-01.html) | 4 |
| [`reports/static-analysis/pmd-after-2026-12-01.html`](reports/static-analysis/pmd-after-2026-12-01.html) | 0 |
| [`reports/static-analysis/pmd-final-2026-12-07.html`](reports/static-analysis/pmd-final-2026-12-07.html) (rerun on the final code) | 0 |

Those 4 were low-level issues rather than real bugs, so we also tried the stricter `design`, `multithreading` and `security` rule sets. That run ([`pmd-stricter-rules-attempt-2026-12-01.html`](reports/static-analysis/pmd-stricter-rules-attempt-2026-12-01.html)) reported 58 violations, but none were bugs: most were "Law of Demeter" warnings on getter chains, plus complexity and "data class" warnings on our entities. We left those rule sets out of the build for that reason.

Since PMD did not find real bugs, we also ran an **AI code review** (Claude Code) over the service code. It found 3 bugs, which are now fixed:

| Bug | Fix |
|---|---|
| Space search threw `LazyInitializationException` when called outside a transaction | `findAvailableSpaces` is now transactional |
| `GET /api/spaces/search` returned 500 when two places had the same name | Place names are now unique in the database (changed in #45) |
| A cancellation at the refund deadline could return a refund with a "No refund" explanation | The current time is read once per cancellation |

The review reports are [`ai-review-before-2026-12-01.md`](reports/static-analysis/ai-review-before-2026-12-01.md) and [`ai-review-after-2026-12-05.md`](reports/static-analysis/ai-review-after-2026-12-05.md). We reran the review on the final code ([`ai-review-final-2026-12-07.md`](reports/static-analysis/ai-review-final-2026-12-07.md)); it found no new bugs and lists the known issues we left as they are.

## Third-Party Code

No third-party source code is copied into this repository. Every library is downloaded by a package manager from its public registry when you build:

- **Service (Maven, from Maven Central, declared in `pom.xml`):** Spring Boot (web, data JPA, validation, test), Hibernate, the PostgreSQL and H2 JDBC drivers, JUnit 5, Mockito, Testcontainers (PostgreSQL module), and the build plugins JaCoCo, Checkstyle and PMD.
- **Client (npm, from the npm registry, declared in `client-app/package.json`):** React and React DOM, Vite with `@vitejs/plugin-react`, and Vitest with `@vitest/ui` for the end-to-end tests. `node_modules/` is not committed.

The project skeleton was generated with [Spring Initializr](https://start.spring.io/).

## Project Management

Tasks for each team member are tracked in GitHub Projects: https://github.com/users/shriyamani/projects/3

## AI Documentation
### Iteration 1:
#### 1. Free CLI AI Tool OpenCode: https://opencode.ai/

**Usage:** Used to fill in javadoc comments so that the checkstyle run would come back clean
- **Prompt:** Modify all files added on the feature/spaces-crud branch so that it aligns with the rules defined in the checkstyle.xml ruleset.
    - OpenCode: 45,433 tokens   (Big Pickle model)
- **Prompt:** Implement the CRUD endpoints for managing the space objects.
    - OpenCode: 60,743 tokens (Big Pickle model)

#### 2. Gemini Pro 3.8 Flash (Student Subscription) within VS Code

**Usage:** Designed and implemented list user reservations endpoint and space report tool. Designed DTO records, and added repository queries. Generated unit tests. Wrote JavaDoc comments.

- **Prompt:** Implement the endpoint at GET /api/reservations. It should take a required userID and optional query parameters startDate, endDate, placeId, and spaceId. Return a list of ReservationResponse objects. Include JavaDoc comments.
    - ~8,500 tokens
- **Prompt:** Implement GET /api/reports/spaces. Inputs are required placeId, startDate, and endDate, with an optional spaceId. Calculate the following metrics for each space in the place: total reservations, total booked hours, average duration, space utilization percentage, peak booking hour, peak booking date, average group size, average capacity used percentage, and total revenue. Throw appropriate errors. In the chat window, output a sample response payload. Include JavaDoc comments.
    - ~13,800 tokens

#### 3. Claude Code Opus 5.5 (Medium)

**Usage:** Helped to design and implement the database setup and data model configuration (entity and repository construction)

- **Prompt:** For local development, create a Docker yaml file that creates a PostgreSQL database which can be shared
  amongst multiple developers to spin up a database for local development. List out all the associated commands to start,
  run, view and test with the database. Additionally, configure the repository to point to the Docker PostgreSQL DB.
  For unit testing purposes, create and configure an in-memory H2 database.
  - ~2,000 tokens
- **Prompt:**   Attached is the documentation for the space booking API service we are constructing. In order for everyone to build
  their endpoints, there needs to be a shared foundation upon which to iterate. Help ideate on the data model for this
  API service: the entities, repositories and error handling that every endpoint will use.
  - ~12,000 tokens
- **Prompt:** Help create the API tests necessary using Postman. Create both the seed file as well as the run commands
  - ~19,500 tokens
- **Prompt:** Help create the README for this repository. Be sure to format everything clearly, and include information about Postman,
checkstyle and test reports, and refine the endpoints logic.
  - ~36,000 tokens


### Iteration 2:
#### 1. Gemini 4 Hydrogen (Student Subscription) within VS Code
**Usage**: Designed and implemented the booker registration and lookup endpoints (POST /api/bookers, GET /api/bookers/{bookerId}) and the client registration endpoint (POST /api/clients), including DTOs, input validation, controller tests, and documentation updates. Wrote JavaDoc comments. \
- **Prompt**: Add endpoints to register a new booker (POST /api/bookers) and look up a booker by ID (GET /api/bookers/{bookerId}). Validate the inputs, return 409 Conflict if the booker ID already exists, and add controller tests and JavaDoc comments. 
  - ~11,200 tokens
- **Prompt**: Add a POST /api/clients endpoint so each client instance can register with a name and get back a generated clientId UUID. Include the entity, repository, service, tests, and JavaDoc comments.
  - ~7,400 tokens
- **Prompt**: Update README.md and the test docs to match the current endpoints, CI setup, and coverage report.
  - ~5,500 tokens


#### 2. Claude Pro
**Session Tokens: ~90k** 
- **Prompt 1**: Add unit tests for services.Document unit tests in unit tests documentation.
- **Prompt 2**: Update unit tests to reflect new Services.
- **Prompt 3**: Update unit tests documentation to reflect new Services.

**Session Token: ~120k**
- **Prompt 1**: Based on the given README.txt, list the needed class tests and integration tests both internal and external
- **Prompt 2**: Based on the given endpoints listed in README.txt, list the needed API tests for each endpoint based on its equivalence partitions

**Session Token: ~100k**
- **Prompt 1**: Based on this service’s endpoints, how would I set up a React client application that uses this API?
- **Prompt 2**: Based on this client code, how would I modify it to have a more user friendly UI?


#### 3. Claude Code (Opus 5.5)
**Usage**: Implement end-to-end tests where the newly created client exercises the functionality of our API service, both automatically using Vitest as well as manually with a checklist for users.
- **Prompt**: Review the client application located in the client-app directory. Design end-to-end service tests for the client to exercise our API’s functionality comprehensively.
  - Tokens: ~180,000
- **Prompt**: Review the Vitest end to end test failure and make the fix leading to the stray failing test. Explain exactly what caused this error.
  - Tokens: ~150,000
- **Prompt**: Modify all the existing tests in the codebase such that the API service uses the new client registration endpoint and tracks client instances
  - Tokens: ~200,000
- **Prompt**: Fill any testing gaps both in end to end tests as well as in class, unit, integration and API tests.
  - Tokens: ~130,000
- **Prompt**: Fill in any documentation gaps: add any missing information or remove stale, outdated information from all documentation files
  - Tokens: ~150,000
  
**Files that contain AI-generated elements:**

- src/main/java/com/jasaks/model 
- src/main/java/com/jasaks/repository 
- src/main/java/com/jasaks/dto 
- src/main/java/com/jasaks/service 
- src/main/java/com/jasaks/controller 
- src/test/java/com/jasaks/service 
- src/test/java/com/jasaks/controller 
- postman/
- reports/static-analysis/ai-review-before-2026-12-01.md 
- reports/static-analysis/ai-review-after-2026-12-05.md
- client-app/e2e
- client-app/src
- API_TESTS.md
- CLASS_TESTS.md
- UNIT_TESTS.md
- README.md


## Client Application 

### Room Booking Client Application ###
#### Overview

The Room Booking Client is an independent web application that allows users to interact with the space booking API and it's located in the client-app folder.

The client communicates with the service through HTTP requests and JSON responses and does not directly access the service's database or depend on its internal implementation.


#### Features
- Sign up as a new booker (**Register Booker**) or sign in with an existing Booker ID (**Save User**).
- Browse and search available spaces
- Filter spaces by place, time, capacity, and amenities
- Create room reservations
- View your reservations.
- Cancel reservations and view refund information.
- View personal usage: total spending, booked hours, upcoming bookings, and past booking

#### What the client does on its own

- When a place ID is typed in the search box, the ID is resolved to the place's name before searching
- Computes each booker's usage summary (total spending, booked hours, upcoming and past bookings) from their reservations

#### Client registration and bookers

On first start, each copy of the client registers itself with `POST /api/clients` and saves the
`clientId` it receives in the browser's Local Storage. Every later request sends that ID in the
`X-Client-ID` header, which is how the service tells client instances apart. A different browser or
computer registers separately and gets its own ID.

Bookers are separate from client instances: one client instance can be used by many bookers, and one
booker can use several instances. New bookers sign up with **Register Booker** (`POST /api/bookers`);
existing bookers sign in with **Save User**, which checks the ID with `GET /api/bookers/{bookerId}`.

If you used an earlier version of the client, delete `room_booking_client_id` and `booker_id` from
Local Storage once, then reload.

#### Technology Stack
- React
- Vite
- JavaScript
- HTML/CSS
- Fetch API
-  Installation

#### To build and run application

Navigate to the client application directory:
```
cd client-app
```

Install dependencies:
```
npm install
```
Configuration

Create a .env file in the client-app directory and set service URL. Ex:
```
VITE_API_BASE_URL=http://localhost:8080
```
Replace the URL with the deployed cloud API service URL when connecting to the cloud service. Refer to .env.example if needed. 
```
VITE_API_BASE_URL=https://jasaks-api-371247950821.us-east1.run.app
VITE_API_KEY=<api key>
```
The cloud service needs the API key (see [API Key](#api-key)); leave `VITE_API_KEY` out for a local service.

##### Running the Client

Start the development server:
```
npm run dev
```

Open the URL displayed in the terminal, usually:
http://localhost:3000




