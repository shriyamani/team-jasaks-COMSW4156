# Client End-to-End Checklist (Manual)

The automated E2E tests (`client-app/e2e/`) check the client's API calls. This checklist is for manual
testing. It covers the following testing scenarios: \
1. **Client UI** (buttons, messages, the cancel dialog, the usage summary)
2. Two client instances on two different machines using the cloud service at the same time.

Checks where the UI only shows the service's result are automated in `e2e/client-service.test.js`
(run with `npm run test:e2e` while the service is running), so they are not repeated here:
search that leaves out a room that's too small, backwards search times, searching outside opening
hours, a booked room disappearing from search, a cancelled room reappearing, and a booker not
seeing another booker's reservations.

Follow these checklist steps in order. Each step lists exactly what command to run or what UI element to
interact with, what you should see, and optionally a command that confirms that result.
---
## Part A: Setup

### A1. Pick where the service runs

**Option 1: local service** (repo root, three terminals)
```bash
# Terminal 1: Spin up the database and run the API service
docker compose down -v
docker compose up -d
mvn spring-boot:run

# Terminal 2: Load the seed data
docker exec -i jasaks-postgres psql -U jasaks -d jasaks < postman/seed.sql
export BASE=http://localhost:8080
```

**Option 2: cloud service** (the seed data is already loaded there)
```bash
export BASE=https://jasaks-api-371247950821.us-east1.run.app
curl -s "$BASE/api/spaces?placeId=1000" -o /dev/null -w 'HTTP %{http_code}\n'
```

### A2. Create a new Space

The client can't create spaces, so create one programmatically.
```bash
curl -s -X POST "$BASE/api/spaces" -H 'Content-Type: application/json' \
  -d "{\"spaceName\":\"Checklist Room $(date +%Y%m%d-%H%M)\",\"capacity\":6,\"hourlyRate\":20.00,\"amenities\":[\"wifi\",\"projector\"],\"placeId\":1000}"
```
Write down the `spaceId` and `spaceName` from the response. Below, they're called **R** and **R-name**.
```bash
export R=<spaceId from the response>
```

### A3. Start the client

```bash
cd client-app
npm install
echo "VITE_API_BASE_URL=$BASE" > .env       # points the client at the service chosen in A1
npm run dev                                 # then open http://localhost:5173
```
If you change `.env` later, stop and re-run `npm run dev`.

**Test data used throughout:**

| Item | Value |
|---|---|
| Place | ID `1000`, name `Postman Test Library`, open 08:00–22:00, 80% refund if cancelled 24+ hours ahead |
| Bookers | `postman-booker-1`, `postman-booker-2` |
| Room R | capacity 6, $20/hour, amenities `wifi`, `projector` |
| Date | **June 15, 2027** |

---

## Part B: One client (one laptop)

| # | What to do (exact inputs) | Expected result | Check with the service (optional) | Pass? |
|---|---|---|---|---|
| B1 | Type Booker ID `postman-booker-1` in text box "Enter your Booker ID"→ click **Save User** | Green message: **"User ID saved successfully."** | – | |
| B2 | **Find Available Spaces** section → click **Load All Spaces** | **"Spaces loaded successfully."** Room **R-name** appears in the list | `curl -s "$BASE/api/spaces/$R"` | |
| B3 | In **Find Available Spaces** section, fill in the following information <br/> - Place Name or Place ID: `Postman Test Library`. <br/> - Start: Jun 15 2027, 10:00 AM. <br/> - End: Jun 15 2027, 12:00 PM. <br/>- Minimum Capacity: `4`.<br/> - Amenities: `projector` <br/>→ **Search Available Spaces** | **"Search completed."** R is listed with **Estimated Price: $40.00** | `curl -s -G "$BASE/api/spaces/search" --data-urlencode "placeName=Postman Test Library" --data-urlencode "startTime=2027-06-15T10:00" --data-urlencode "endTime=2027-06-15T12:00" --data-urlencode "minCapacity=4" --data-urlencode "amenities=projector"` | |
| B4 | Same inputs as B3, but change **Place Name or Place ID** to `1000` | Same results as B3 | – | |
| B5 | Search with same inputs as B3 → Click **Select Space** → Group Size `4` → **Confirm Reservation** | **"Reservation created successfully! Reservation ID: N"**. Write down **N** | `curl -s "$BASE/api/reservations?userId=postman-booker-1"` <br/>Shows N, status `CONFIRMED`, price `40.00` | |
| B6 | Search with same B3 inputs but change **Start** to 12:00 PM, **End** to 1:00 PM, **Minimum Capacity** to `1`, and no amenities | Space **is** listed (back-to-back with 10–12 is allowed) | – | |
| B7 | From B6's results, click **Select Space** for the space. Change **Start** to **11:00 AM** (leave **End** at 1:00 PM), set **Group Size** to `2` → click **Confirm Reservation** | Red error: **"Space is already reserved for part of that period"**. No new reservation | `curl -s "$BASE/api/reservations?userId=postman-booker-1"` <br/>has no new 11:00 booking | |
| B8 | Search with same B3 inputs but change **Start** to 2:00 PM, **End** to 3:00 PM, **Minimum Capacity** to `1` → click **Select Space** → set **Group Size** to `10` → click **Confirm Reservation** | Red error: **"groupSize 10 exceeds the capacity of space R (6)"** | – | |
| B9 | **My Usage** tab → note the five numbers (Total Spending, Total Reservations, Total Booked Hours, Upcoming Bookings, Past Bookings) | Numbers shown, no error. (This booker may have older bookings) | – | |
| B10 | **My Reservations** tab → Click **Load My Reservations** | **"Reservations loaded successfully."** Reservation #N shows Space name, Start `2027-06-15T10:00`, End `2027-06-15T12:00`, Status `CONFIRMED`, Price `40` | – | |
| B11 | On Reservation #N click **Cancel Reservation** → in the dialog click **Cancel** | Nothing changes; #N is still `CONFIRMED` | – | |
| B12 | On Reservation #N click **Cancel Reservation** → in the dialog click **OK** | **"Reservation cancelled. Refund: 32"** (80% of $40). #N now shows `CANCELLED` and no Cancel button | `curl -s "$BASE/api/reservations?userId=postman-booker-1"` shows N as `CANCELLED` with `refundAmount` 32.00 | |
| B13 | **My Usage** → Click **Refresh Usage**, compare with B9 | - **Total Spending** = $40.00 less <br/>-  **Total Booked Hours** = 2.00 hours less <br/>- **Upcoming Bookings** = 1 less <br/> - **Total Reservations** = unchanged <br/>(cancelled bookings still count as reservations) | – | |
| B14 | Clear the Booker ID field → Click **Save User** | Red error: **"Please enter a Booker ID."** | – | |

---

## Part C: Two clients on two machines (cloud service)

Use **two laptops**, A and B. During setup, both computers should run the service from the cloud. Only one person does A2 (creates the room) and records the space ID and space name.

| # | What to do | Expected result | Pass? |
|---|---|---|---|
| C1 | **A:** Create Booker `postman-booker-1`. <br/> **B:** Create Booker `postman-booker-2`. <br/>Both: **Load All Spaces** | Both see room with the recorded Space name | |
| C2 | **A:** In "Find Available Spaces", search with the following inputs:<br/>- **Start**: Jun 15 2027, 4:00 PM, <br/>- **End**: Jun 15 2027, 5:00 PM<br/>- **Minimum Capacity**: `1` <br/>→ Select the Space → Set **Group Size** to `2` → Click **Confirm Reservation** | A sees "Reservation created successfully! Reservation ID: M" | |
| C3 | **B:** Use the same inputs from C2 to search the same 4:00–5:00 PM window | Space is **not** listed on B (B sees A's booking through the service) | |
| C4 | **B:** Use the same inputs from C2, but change **Start** to 5:00 PM and **End** to 6:00 PM <br/>→ Select the Space → Change **Start** to **4:30 PM** → Click **Confirm Reservation** | B gets **"Space is already reserved for part of that period"** | |
| C5 | **B:** Go to tab **My Reservations** → Click **Load My Reservations** | B does **not** see A's reservation M | |
| C6 | **A and B:** both use the same inputs from C2, but change **Start** to 7:00 PM and **End** to 8:00PM → Click **Select Space** on the Space → Count down together and both click **Confirm Reservation** at the same time | **Exactly one** laptop gets "Reservation created successfully!"; the other gets the "already reserved" error. Two successes means a double booking, which is a bug! (Locking gets rid of this book) | |

Check C6 with the service (one confirmed booking at 19:00 means pass):
```bash
curl -s "$BASE/api/reservations?userId=postman-booker-1"; echo; curl -s "$BASE/api/reservations?userId=postman-booker-2"
```

---

## Checklist Run Log

Add a row each time you run the checklist. List each step run along with the output.

| Date | Tester(s) | Service (local/cloud) | Result | Notes |
|---|---|---|---|---|
| | | | | |