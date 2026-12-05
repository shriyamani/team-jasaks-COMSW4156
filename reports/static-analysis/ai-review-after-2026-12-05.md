# AI code review: after

- **Tool:** Claude Code (Claude Fable 5.2)
- **Date:** 2026-12-05
- **Code reviewed:** `SpaceService`, `ReservationService` and `Place`, re-read in full

All three bugs from `ai-review-before-2026-12-01.md` are fixed, and the review found
no new problems in the changed code.

| # | Bug | Fix |
|---|---|---|
| 1 | Search fails outside a transaction | `findAvailableSpaces` is now `@Transactional(readOnly = true)` |
| 2 | 500 for duplicate place names | `Place.placeName` is now a unique column, so two places can no longer share a name. This was changed in PR #45, not in the static analysis PR |
| 3 | Refund and explanation can disagree | `cancelReservation` reads the time once and passes it to `calculateRefund` and `getRefundExplanation` |

The items listed under "Noticed but not fixed here" in the before report
are still open, apart from the two already marked as fixed in PRs #44 and #45.
