# AI code review: after

- **Tool:** Claude Code (Claude Fable 5.2)
- **Date:** 2026-12-01
- **Code reviewed:** the three files changed by the fixes, re-read in full

All three bugs from `ai-review-before-2026-12-01.md` are fixed, and the review found
no new problems in the changed code.

| # | Bug | Fix |
|---|---|---|
| 1 | Search fails outside a transaction | `findAvailableSpaces` is now `@Transactional(readOnly = true)` |
| 2 | 500 for duplicate place names | `findIdByName` selects `MIN(placeId)`, so it returns the lowest ID, or null if there is no match |
| 3 | Refund and explanation can disagree | `cancelReservation` reads the time once and passes it to `calculateRefund` and `getRefundExplanation` |

The items listed under "Noticed but not fixed here" in the before report
are still open.
