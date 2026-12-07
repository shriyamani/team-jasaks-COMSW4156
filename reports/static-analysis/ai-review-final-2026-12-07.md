# AI code review: final code

- **Tool:** Claude Code (Claude Fable 5.2)
- **Date:** 2026-12-07
- **Code reviewed:** all of `src/main/java/com/jasaks` (46 files), at commit `153ae19`
- **How:** the code was read, not run, looking for real bugs rather than style issues

This is a rerun of the review on the final code, which has grown since the
first review (booker and client registration, client IDs on reservations,
row locking against double booking, and the API key check).

## Result

No new bugs were found, so no code was changed because of this review.

The three bugs from `ai-review-before-2026-12-01.md` are still fixed:

| # | Bug | Still fixed? |
|---|---|---|
| 1 | Search fails outside a transaction | Yes, `findAvailableSpaces` is `@Transactional(readOnly = true)` |
| 2 | 500 for duplicate place names | Yes, `Place.placeName` is a unique column |
| 3 | Refund and explanation can disagree | Yes, `cancelReservation` reads the time once |

## Known issues left as they are

These were noticed during the reviews. None is a crash or data-loss bug,
and each needs a team decision or a test change rather than a quick fix.

- The "no refund" explanation is missing a space ("less than 24hours
  before the start time"). A unit test currently expects this exact text.
- Search accepts a window that crosses midnight, although a reservation
  must be on one day.
- No code ever sets a reservation to `COMPLETED`.
- Deleting a space at the same moment someone books it can return a 500
  instead of a 409, because the "has reservations" check is not locked.
- A request rejected for a missing API key has no CORS headers, so the
  browser client shows a generic network error instead of the 401 message.
