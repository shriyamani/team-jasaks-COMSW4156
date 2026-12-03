# AI code review: before

- **Tool:** Claude Code (Claude Fable 5.2)
- **Date:** 2026-12-01
- **Code reviewed:** all of `src/main/java/com/jasaks`, at commit `29628db`
- **How:** the code was read, not run, looking for real bugs rather than style issues

PMD only reported low-level issues on this code (see the README), so we
also used an AI review, which the assignment allows.

## Bugs found

### 1. Space search fails outside a transaction

`SpaceService.findAvailableSpaces` (line 153) is the only read method in
the class without `@Transactional`. It reads a space's amenities and its
place, which are lazily loaded, so calling it with no session open throws
`LazyInitializationException`. It only works over HTTP because Spring keeps
a session open for the whole request by default.

### 2. Search returns 500 when two places have the same name

`PlaceRepository.findIdByName` (line 19) returns a single ID, but nothing
makes place names unique. With two places of the same name the query throws
`IncorrectResultSizeDataAccessException`, and `GET /api/spaces/search`
returns a 500 for that name.

### 3. Refund amount and explanation can disagree

`ReservationService.cancelReservation` (lines 245 to 263) reads the current
time three times: for the "already started" check, in `calculateRefund`,
and again in `getRefundExplanation`. If the refund deadline passes between
those reads, the response can contain a refund amount together with a
"No refund" explanation.

## Noticed but not fixed here

- Searches slightly over 24 hours and negative `minCapacity` are accepted
  (fixed in PR #44).
- Two simultaneous bookings for one slot can both succeed (fixed in PR #45).
- Search accepts a window that crosses midnight, although a reservation
  must be on one day. Needs a team decision.
- No code ever sets a reservation to `COMPLETED`. Needs a team decision.
- `Space.setAmenities` clears the set before copying, so passing a space
  its own amenities would empty them. Nothing in the service does this.
