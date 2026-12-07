# API tests

This is the documentation for the API tests and the equivalence partitions they cover, organized by each file.

The new tests are grouped by resource: all of `/api/spaces` in one file and all of `/api/reservations` in another, with one `@Nested` class per endpoint. Nested classes share ApiTestBase's fixture and one Spring context.

In the tables below, `SpaceApiTest.SpaceCrud.methodName` means the method in nested class `SpaceCrud` of `SpaceApiTest.java`; in surefire reports it shows as `SpaceApiTest$SpaceCrud`.

## Partitions by endpoint

**V** = valid partition, **I** = invalid partition, **B** = boundary value. "Expected" is the HTTP status. Boundaries are tested at, just below and just above the edge wherever the input is ordered. The test setup uses a place open 08:00 to 20:00 in `America/New_York`, with refundHours 24 and refundPercent 50. It has a space with capacity 6 at 20.00 an hour. Dates are in 2030 unless the partition needs a past date.

### E1 `GET /api/spaces` (class: `SpaceControllerTests` and `SpaceApiTest`)

| Input   | Partition                                | Type | Expected (Status code, behavior) | Test                                                                  |
|---------|------------------------------------------|------|----------------------------------|-----------------------------------------------------------------------|
| placeId | absent                                   | V    | 200, every space                 | `SpaceApiTest.SpaceCrud.ListSpaces.listsAllSpaces`                    |
| placeId | a place with spaces                      | V    | 200, only that place's spaces    | `SpaceControllerTests.listSpacesCanBeFilteredByPlace`                 |
| placeId | a place with no spaces, or no such place | V    | 200, `[]` (empty list)           | `SpaceApiTest.SpaceCrud.ListSpaces.listIsEmptyForAPlaceWithoutSpaces` |
| placeId | not a number (`abc`)                     | I    | 400                              | `SpaceApiTest.SpaceCrud.ListSpaces.rejectsANonNumericPlaceId`         |

### E2 `GET /api/spaces/{spaceId}` (class: `SpaceControllerTests` and `SpaceApiTest`)

| Input   | Partition     | Type | Expected (Status code, behavior) | Test                                                        |
|---------|---------------|------|----------------------------------|-------------------------------------------------------------|
| spaceId | exists        | V    | 200 with every field             | `SpaceControllerTests.getSpaceReturnsSpace`                 |
| spaceId | doesn't exist | I    | 404                              | `SpaceControllerTests.getSpaceReturnsNotFound`              |
| spaceId | not a number  | I    | 400                              | `SpaceApiTest.SpaceCrud.GetSpace.rejectsANonNumericSpaceId` |

### E3 `POST /api/spaces` (class: `SpaceControllerTests`)

| Input        | Partition               | Type | Expected (Status code, behavior) | Test                                                              |
|--------------|-------------------------|------|----------------------------------|-------------------------------------------------------------------|
| whole body   | every field valid       | V    | 201 with the new id              | `SpaceControllerTests.createSpaceReturnsCreatedSpace`             |
| spaceName    | blank `""` or missing   | I    | 400                              | `SpaceApiTest.SpaceCrud.CreateSpace.rejectsEachInvalidField`      |
| capacity     | 1                       | V, B | 201                              | `SpaceApiTest.SpaceCrud.CreateSpace.acceptsTheSmallestValues`     |
| capacity     | 0                       | I, B | 400                              | `SpaceApiTest.SpaceCrud.CreateSpace.rejectsEachInvalidField`      |
| capacity     | -1                      | I    | 400                              | `SpaceApiTest.SpaceCrud.CreateSpace.rejectsEachInvalidField`      |
| capacity     | missing (defaults to 0) | I    | 400                              | `SpaceApiTest.SpaceCrud.CreateSpace.rejectsEachInvalidField`      |
| hourlyRate   | 0.00                    | V, B | 201                              | `SpaceApiTest.SpaceCrud.CreateSpace.acceptsTheSmallestValues`     |
| hourlyRate   | -0.01                   | I, B | 400                              | `SpaceApiTest.SpaceCrud.CreateSpace.rejectsEachInvalidField`      |
| hourlyRate   | missing                 | I    | 400                              | `SpaceApiTest.SpaceCrud.CreateSpace.rejectsEachInvalidField`      |
| placeId      | missing                 | I    | 400                              | `SpaceApiTest.SpaceCrud.CreateSpace.rejectsEachInvalidField`      |
| placeId      | not a number            | I    | 400                              | `SpaceApiTest.SpaceCrud.CreateSpace.rejectsEachInvalidField`      |
| placeId      | doesn't exist           | I    | 404                              | `SpaceControllerTests.createSpaceWithUnknownPlaceReturnsNotFound` |
| amenities    | missing                 | V    | 201, `[]`                        | `SpaceApiTest.SpaceCrud.CreateSpace.defaultsAmenitiesToEmpty`     |
| amenities    | mixed case (`["WiFi"]`) | V    | 201, stored as `["wifi"]`        | `SpaceApiTest.SpaceCrud.CreateSpace.lowercasesAmenities`          |
| body         | malformed JSON          | I    | 400                              | `SpaceApiTest.SpaceCrud.CreateSpace.rejectsMalformedJson`         |
| body         | empty                   | I    | 400                              | `SpaceApiTest.SpaceCrud.CreateSpace.rejectsAnEmptyBody`           |
| Content-Type | not JSON (`text/plain`) | I    | 415                              | `SpaceApiTest.SpaceCrud.CreateSpace.rejectsNonJson`               |

### E4 `PUT /api/spaces/{spaceId}` (class: `SpaceControllerTests` and `SpaceApiTest`)

| Input          | Partition                  | Type | Expected (Status code, behavior)                 | Test                                                                   |
|----------------|----------------------------|------|--------------------------------------------------|------------------------------------------------------------------------|
| spaceId + body | space exists, body valid   | V    | 200, every field replaced                        | `SpaceControllerTests.updateSpaceReplacesFields`                       |
| spaceId        | doesn't exist              | I    | 404                                              | `SpaceControllerTests.updateSpaceReturnsNotFound`                      |
| placeId        | a different existing place | V    | 200, space moved                                 | `SpaceApiTest.SpaceCrud.UpdateSpace.updateMovesTheSpaceToAnotherPlace` |
| placeId        | doesn't exist              | I    | 404                                              | `SpaceApiTest.SpaceCrud.UpdateSpace.updateRejectsAnUnknownPlace`       |
| amenities      | omitted                    | V    | 200, amenities cleared (PUT replaces everything) | `SpaceApiTest.SpaceCrud.UpdateSpace.updateWithoutAmenitiesClearsThem`  |
| body           | invalid field              | I    | 400                                              | `SpaceApiTest.SpaceCrud.UpdateSpace.updateRejectsEachInvalidField`     |

### E5 `DELETE /api/spaces/{spaceId}` (class: `SpaceControllerTests` and `SpaceApiTest`)

| Input   | Partition                       | Type                 | Expected (Status code, behavior) | Test                                                                                    |
|---------|---------------------------------|----------------------|----------------------------------|-----------------------------------------------------------------------------------------|
| spaceId | exists, no reservations         | V                    | 204, then GET gives 404          | `SpaceControllerTests.deleteSpaceRemovesIt`                                             |
| spaceId | has an active reservation       | I                    | 409                              | `SpaceControllerTests.deleteSpaceWithReservationsReturnsConflict`                       |
| spaceId | doesn't exist                   | I                    | 404                              | `SpaceApiTest.SpaceCrud.DeleteSpace.deleteUnknownSpaceReturnsNotFound`                  |
| spaceId | deleted a moment ago            | I                    | 404                              | `SpaceApiTest.SpaceCrud.DeleteSpace.deletingTwiceReturnsNotFound`                       |

### E6 `GET /api/spaces/search` (class: `SpaceControllerTests` and `SpaceApiTest`)

Search's 24-hour limit can only be reached at a place open all day, so the duration rows use a second place open 00:00 to 23:59.

| Input                                      | Partition                                                                                 | Type | Expected (Status code, behavior)                      | Test                                                                           |
|--------------------------------------------|-------------------------------------------------------------------------------------------|------|-------------------------------------------------------|--------------------------------------------------------------------------------|
| all                                        | valid, one space matches                                                                  | V    | 200 with estPrice                                     | `SpaceControllerTests.searchAvailableSpacesOkay`                               |
| all                                        | valid, nothing matches                                                                    | V    | 200, `[]`                                             | `SpaceApiTest.SpaceSearch.returnsAnEmptyListWhenNothingMatches`                |
| placeName                                  | doesn't exist                                                                             | I    | 404                                                   | `SpaceApiTest.SpaceSearch.rejectsAnUnknownPlaceName`                           |
| placeName, startTime, endTime, minCapacity | each one missing                                                                          | I    | 400                                                   | `SpaceApiTest.SpaceSearch.rejectsAMissingParameter` (parameterized over the 4) |
| startTime / endTime                        | not ISO date-time (`2030-06-03`, `10am`)                                                  | I    | 400                                                   | `SpaceApiTest.SpaceSearch.rejectsABadDateFormat`                               |
| start vs end                               | start before end                                                                          | V    | 200                                                   | `SpaceControllerTests.searchAvailableSpacesOkay`                               |
| start vs end                               | start equal to end                                                                        | I, B | 400                                                   | `SpaceApiTest.SpaceSearch.rejectsAnEmptyOrReversedWindow`                      |
| start vs end                               | start after end                                                                           | I    | 400                                                   | `SpaceApiTest.SpaceSearch.rejectsAnEmptyOrReversedWindow`                      |
| duration                                   | exactly 24 hours (00:00 to 00:00 next day)                                                | V, B | 200                                                   | `SpaceApiTest.SpaceSearch.allowsExactlyTwentyFourHours`                        |
| duration                                   | 25 hours                                                                                  | I, B | 422                                                   | `SpaceApiTest.SpaceSearch.rejectsMoreThanTwentyFourHours`                      |
| duration                                   | 24 hours 30 minutes                                                                       | I, B | 422 (fixed; was 200)                                  | `SpaceApiTest.SpaceSearch.rejectsTwentyFourHoursAndThirtyMinutes`              |
| startTime of day                           | at opening (08:00)                                                                        | V, B | 200                                                   | `SpaceApiTest.SpaceSearch.acceptsAWindowAtOpeningAndClosing`                   |
| startTime of day                           | 07:59                                                                                     | I, B | 422                                                   | `SpaceApiTest.SpaceSearch.rejectsAWindowOutsideOpeningHours`                   |
| endTime of day                             | at closing (20:00)                                                                        | V, B | 200                                                   | `SpaceApiTest.SpaceSearch.acceptsAWindowAtOpeningAndClosing`                   |
| endTime of day                             | 20:01                                                                                     | I, B | 422                                                   | `SpaceApiTest.SpaceSearch.rejectsAWindowOutsideOpeningHours`                   |
| minCapacity                                | below the space's capacity (5)                                                            | V    | space included                                        | `SpaceApiTest.SpaceSearch.filtersByMinimumCapacity` (parameterized: 5, 6, 7)   |
| minCapacity                                | equal to capacity (6)                                                                     | V, B | space included                                        | `SpaceApiTest.SpaceSearch.filtersByMinimumCapacity`                            |
| minCapacity                                | above capacity (7)                                                                        | V, B | space left out                                        | `SpaceApiTest.SpaceSearch.filtersByMinimumCapacity`                            |
| minCapacity                                | 0                                                                                         | V, B | every space                                           | `SpaceApiTest.SpaceSearch.filtersByMinimumCapacity`                            |
| minCapacity                                | -1                                                                                        | I    | 400 (fixed; was 200)                                  | `SpaceApiTest.SpaceSearch.rejectsANegativeMinimumCapacity`                     |
| minCapacity                                | not a number                                                                              | I    | 400                                                   | `SpaceApiTest.SpaceSearch.rejectsANonNumericMinimumCapacity`                   |
| amenities                                  | absent                                                                                    | V    | amenities ignored                                     | `SpaceApiTest.SpaceSearch.filtersByAmenities`                                  |
| amenities                                  | all present on the space                                                                  | V    | included                                              | `SpaceApiTest.SpaceSearch.filtersByAmenities`                                  |
| amenities                                  | one missing from the space                                                                | V    | left out                                              | `SpaceApiTest.SpaceSearch.filtersByAmenities`                                  |
| amenities                                  | repeated (`?amenities=a&amenities=b`) or comma-separated (`?amenities=a,b`) or mixed case | V    | same result each way                                  | `SpaceApiTest.SpaceSearch.acceptsEachAmenityFormat`                            |
| existing bookings                          | overlapping, touching (ends at startTime), or cancelled                                   | V    | overlapping left out; touching and cancelled included | `SpaceApiTest.SpaceSearch.leavesOutOnlyActuallyBookedSpaces`                   |
| estPrice                                   | a window needing rounding (20 min at 10.00)                                               | V    | 3.33, same as booking                                 | `SpaceApiTest.SpaceSearch.estimatesTheSamePriceAsBooking`                      |

### E7 `GET /api/reservations` (class: `ReservationControllerTests` and `ReservationApiTest`)

| Input                     | Partition                    | Type | Expected (Status code, behavior)    | Test                                                                          |
|---------------------------|------------------------------|------|-------------------------------------|-------------------------------------------------------------------------------|
| userId                    | has reservations             | V    | 200, only theirs                    | `ReservationControllerTests.listsOnlyReservationsBelongingToTheRequestedUser` |
| userId                    | has none, or isn't a booker  | V    | 200, `[]`                           | `ReservationControllerTests.returnsEmptyListForAUserWithoutReservations`      |
| userId                    | missing                      | I    | 400                                 | `ReservationControllerTests.rejectsARequestWithoutAUserId`                    |
| userId                    | blank                        | I    | 400                                 | `ReservationControllerTests.rejectsABlankUserId`                              |
| startDate, endDate        | both given, start before end | V    | 200, filtered                       | `ReservationControllerTests.filtersReservationsByDateRange`                   |
| startDate, endDate        | only one given               | V    | 200, filtered on that side          | `ReservationApiTest.ListReservations.filtersWithOnlyAStartOrAnEndDate`        |
| startDate vs endDate      | equal                        | V, B | 200                                 | `ReservationApiTest.ListReservations.allowsAnEqualStartAndEndDate`            |
| startDate vs endDate      | start after end              | I    | 400                                 | `ReservationControllerTests.rejectsAStartDateAfterTheEndDate`                 |
| startDate / endDate       | bad format                   | I    | 400                                 | `ReservationApiTest.ListReservations.rejectsABadDateFormat`                   |
| reservation vs startDate  | ends exactly at startDate    | B    | left out                            | `ReservationApiTest.ListReservations.excludesAReservationEndingAtStartDate`   |
| reservation vs endDate    | starts exactly at endDate    | B    | left out                            | `ReservationApiTest.ListReservations.excludesAReservationStartingAtEndDate`   |
| placeId                   | given                        | V    | 200, filtered                       | `ReservationControllerTests.filtersReservationsByPlace`                       |
| spaceId                   | given                        | V    | 200, filtered                       | `ReservationControllerTests.filtersReservationsBySpace`                       |
| placeId + spaceId + dates | combined                     | V    | 200, every filter applied           | `ReservationApiTest.ListReservations.combinesAllFilters`                      |
| status                    | cancelled reservations       | V    | 200, included with status CANCELLED | `ReservationApiTest.ListReservations.includesCancelledReservations`           |

### E8 `POST /api/reservations` (class: `ReservationApiTest.CreateReservation`)

| Input               | Partition                                   | Type | Expected (Status code, behavior) | Test                                                                                                                                                      |
|---------------------|---------------------------------------------|------|----------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------|
| whole body          | every field valid                           | V    | 201, CONFIRMED, price            | `ReservationApiTest.CreateReservation.createsAConfirmedReservationWithAPrice`                                                                             |
| bookerId            | blank or missing                            | I    | 400                              | `ReservationApiTest.CreateReservationBoundaries.rejectsEachInvalidField`                                                                                  |
| bookerId            | doesn't exist                               | I    | 404                              | `ReservationApiTest.CreateReservationBoundaries.rejectsAnUnknownBooker`                                                                                   |
| spaceId             | missing                                     | I    | 400                              | `ReservationApiTest.CreateReservationBoundaries.rejectsEachInvalidField`                                                                                  |
| spaceId             | doesn't exist                               | I    | 404                              | `ReservationApiTest.CreateReservation.rejectsAnUnknownSpace`                                                                                              |
| startTime / endTime | missing                                     | I    | 400                              | `ReservationApiTest.CreateReservationBoundaries.rejectsEachInvalidField`                                                                                  |
| end vs start        | end after start                             | V    | 201                              | `ReservationApiTest.CreateReservation.createsAConfirmedReservationWithAPrice`                                                                             |
| end vs start        | end equal to start                          | I, B | 400                              | `ReservationApiTest.CreateReservationBoundaries.rejectsEndEqualToStart`                                                                                   |
| end vs start        | end before start                            | I    | 400                              | `ReservationApiTest.CreateReservation.rejectsEndBeforeStart`                                                                                             |
| start vs now        | future                                      | V    | 201                              | `ReservationApiTest.CreateReservation.createsAConfirmedReservationWithAPrice`                                                                             |
| start vs now        | past                                        | I    | 422                              | `ReservationApiTest.CreateReservation.rejectsAWindowInThePast`                                                                                           |
| groupSize           | 1                                           | V, B | 201                              | `ReservationApiTest.CreateReservationBoundaries.acceptsAGroupOfOne`                                                                                       |
| groupSize           | 0                                           | I, B | 400                              | `ReservationApiTest.CreateReservationBoundaries.rejectsEachInvalidField`                                                                                  |
| groupSize           | -1                                          | I    | 400                              | `ReservationApiTest.CreateReservationBoundaries.rejectsEachInvalidField`                                                                                  |
| groupSize           | missing                                     | I    | 400                              | `ReservationApiTest.CreateReservationBoundaries.rejectsEachInvalidField`                                                                                  |
| groupSize           | equal to capacity (6)                       | V, B | 201                              | `ReservationApiTest.CreateReservationBoundaries.acceptsAGroupEqualToCapacity`                                                                             |
| groupSize           | capacity + 1 (7)                            | I, B | 400                              | `ReservationApiTest.CreateReservation.rejectsAGroupLargerThanTheSpace`                                                                                    |
| startTime of day    | at opening (08:00)                          | V, B | 201                              | `ReservationApiTest.CreateReservationBoundaries.acceptsAWindowAtOpeningAndClosing`                                                                        |
| startTime of day    | 07:59                                       | I, B | 422                              | `ReservationApiTest.CreateReservation.rejectsAWindowOutsideOperatingHours`, `ReservationApiTest.CreateReservationBoundaries.rejectsOneMinuteOutsideHours` |
| endTime of day      | at closing (20:00)                          | V, B | 201                              | `ReservationApiTest.CreateReservationBoundaries.acceptsAWindowAtOpeningAndClosing`                                                                        |
| endTime of day      | 20:01                                       | I, B | 422                              | `ReservationApiTest.CreateReservationBoundaries.rejectsOneMinuteOutsideHours`                                                                             |
| dates               | start and end on different days             | I    | 422                              | `ReservationApiTest.CreateReservationBoundaries.rejectsAWindowSpanningTwoDays`                                                                            |
| overlap             | no other booking                            | V    | 201                              | `ReservationApiTest.CreateReservation.createsAConfirmedReservationWithAPrice`                                                                             |
| overlap             | touches another booking (starts at its end) | V, B | 201                              | `ReservationApiTest.CreateReservationBoundaries.acceptsABookingThatStartsWhenAnotherEnds`                                                                 |
| overlap             | overlaps an active booking                  | I    | 409                              | `ReservationApiTest.CreateReservation.rejectsAnOverlappingReservation`                                                                                    |
| overlap             | overlaps only a cancelled booking           | V    | 201                              | `ReservationApiTest.CreateReservationBoundaries.acceptsASlotFreedByACancellation`                                                                         |
| body / Content-Type | malformed JSON / not JSON                   | I    | 400 / 415                        | `ReservationApiTest.CreateReservationBoundaries.rejectsMalformedJson`, `ReservationApiTest.CreateReservationBoundaries.rejectsNonJson`                    |
| X-Client-ID header | a registered client ID | V | success; the response's `createdByClientId` is that ID (create) | `ReservationApiTest.CreateReservation.createsAConfirmedReservationWithAPrice` |
| X-Client-ID header | missing | I | 400 | `ReservationApiTest.CreateReservation.rejectsARequestWithoutAClientId` |
| X-Client-ID header | never registered (`not-registered`) | I | 401, `detail` "Unknown client: not-registered" | `ReservationApiTest.CreateReservation.rejectsAnUnregisteredClientId` |

### E9 `PATCH /api/reservations/{reservationId}` (class: `ReservationApiTest.ModifyReservation`)

| Input         | Partition                             | Type | Expected (Status code, behavior) | Test                                                                                                          |
|---------------|---------------------------------------|------|----------------------------------|---------------------------------------------------------------------------------------------------------------|
| body          | new window                            | V    | 200, repriced                    | `ReservationApiTest.ModifyReservation.changesTheWindowAndRecalculatesThePrice`                                |
| body          | fields omitted                        | V    | 200, omitted fields kept         | `ReservationApiTest.ModifyReservation.keepsFieldsThatAreLeftOut`                                              |
| new window    | inside its own old window             | V    | 200 (no self-conflict)           | `ReservationApiTest.ModifyReservation.shrinkingItsOwnWindowDoesNotConflictWithItself`                         |
| reservationId | doesn't exist                         | I    | 404                              | `ReservationApiTest.ModifyReservation.rejectsAnUnknownReservation`                                            |
| bookerId      | another booker                        | I    | 403                              | `ReservationApiTest.ModifyReservation.rejectsAModificationByAnotherBooker`                                    |
| bookerId      | blank or missing                      | I    | 400                              | `ReservationApiTest.ModifyReservationBoundaries.rejectsAMissingBookerId`                                      |
| bookerId      | doesn't exist                         | I    | 404                              | `ReservationApiTest.ModifyReservationBoundaries.rejectsAnUnknownBooker`                                       |
| status        | CANCELLED                             | I    | 409                              | `ReservationApiTest.ModifyReservation.rejectsACancelledReservation`                                           |
| current start | already started                       | I    | 409                              | `ReservationApiTest.ModifyReservation.rejectsAReservationThatHasAlreadyStarted`                               |
| new start     | in the past                           | I    | 422                              | `ReservationApiTest.ModifyReservation.rejectsReschedulingIntoThePast`                                         |
| groupSize     | capacity + 1                          | I, B | 400                              | `ReservationApiTest.ModifyReservation.rejectsAGroupLargerThanTheSpace`                                        |
| groupSize     | 0                                     | I, B | 400                              | `ReservationApiTest.ModifyReservationBoundaries.rejectsAZeroGroupSize`                                        |
| new window    | outside hours                         | I    | 422                              | `ReservationApiTest.ModifyReservation.rejectsAWindowOutsideOperatingHours`                                    |
| new window    | overlaps another booking              | I    | 409                              | `ReservationApiTest.ModifyReservation.rejectsOverlapWithAnotherReservation`                                   |
| spaceId       | another existing space                | V    | 200, moved and repriced          | `ReservationApiTest.ModifyReservationBoundaries.movesToAnotherSpace`                                          |
| spaceId       | another space too small for the group | I    | 400                              | `ReservationApiTest.ModifyReservationBoundaries.rejectsAMoveToASpaceTooSmall`                                 |
| spaceId       | doesn't exist                         | I    | 404                              | `ReservationApiTest.ModifyReservationBoundaries.rejectsAnUnknownSpace`                                        |
| end vs start  | end equal to start                    | I, B | 400                              | `ReservationApiTest.ModifyReservationBoundaries.rejectsEndEqualToStart`                                       |
| X-Client-ID header | a registered client ID | V | success; the response's `createdByClientId` is that ID (create) | `ReservationApiTest.ModifyReservation` tests send it through the shared helpers |
| X-Client-ID header | missing | I | 400 | `ReservationApiTest.ModifyReservation.rejectsARequestWithoutAClientId` |
| X-Client-ID header | never registered (`not-registered`) | I | 401, `detail` "Unknown client: not-registered" | `ReservationApiTest.ModifyReservation.rejectsAnUnregisteredClientId` |

### E10 `POST /api/reservations/{id}/cancel` (class: `ReservationControllerTests` and `ReservationApiTest.CancelReservation`)

| Input            | Partition                              | Type | Expected (Status code, behavior)      | Test                                                                                                              |
|------------------|----------------------------------------|------|---------------------------------------|-------------------------------------------------------------------------------------------------------------------|
| all              | owner, CONFIRMED, more than 24 h ahead | V    | 200, 50% refund                       | `ReservationControllerTests.cancelsAReservationAndReturnsTheRefund`                                               |
| id               | doesn't exist                          | I    | 404                                   | `ReservationApiTest.CancelReservation.rejectsAnUnknownReservation`                                                |
| id               | not a number                           | I    | 400                                   | `ReservationApiTest.CancelReservation.rejectsANonNumericId`                                                       |
| bookerId         | missing                                | I    | 400                                   | `ReservationApiTest.CancelReservation.rejectsAMissingBookerId`                                                    |
| bookerId         | another booker                         | I    | 403                                   | `ReservationApiTest.CancelReservation.rejectsCancellationByAnotherBooker`                                         |
| status           | already CANCELLED                      | I    | 409                                   | `ReservationControllerTests.rejectsCancellationOfAnAlreadyCancelledReservation`                                   |
| status           | COMPLETED                              | I    | 409                                   | `ReservationApiTest.CancelReservation.rejectsACompletedReservation`                                               |
| start vs now     | already started                        | I    | 409                                   | `ReservationControllerTests.rejectsCancellationOfAReservationThatAlreadyStarted`                                  |
| time until start | exactly 24 h (refundHours)             | V, B | 200, refund given                     | `ReservationApiTest.CancelReservation.refundsOutsideTheCutoff` (2 minutes past; exactly 24 h needs a fixed clock) |
| time until start | 23 h 59 min                            | V, B | 200, refund 0                         | `ReservationApiTest.CancelReservation.noRefundInsideTheCutoff` (2 minutes inside)                                 |
| refundPercent    | 0                                      | V, B | 200, refund 0.00                      | `ReservationApiTest.CancelReservation.refundsNothingAtZeroPercent`                                                |
| refundPercent    | 100                                    | V, B | 200, full price                       | `ReservationApiTest.CancelReservation.refundsEverythingAtOneHundredPercent`                                       |
| after cancelling | GET the user's list                    | V    | status CANCELLED, slot bookable again | `ReservationApiTest.CancelReservation.aCancelledBookingFreesItsSlot`                                              |
| X-Client-ID header | a registered client ID | V | success; the response's `createdByClientId` is that ID (create) | `ReservationApiTest.CancelReservation` tests send it through the shared helpers |
| X-Client-ID header | missing | I | 400 | `ReservationApiTest.CancelReservation.rejectsARequestWithoutAClientId` |
| X-Client-ID header | never registered (`not-registered`) | I | 401, `detail` "Unknown client: not-registered" | `ReservationApiTest.CancelReservation.rejectsAnUnregisteredClientId` |

### E11 `GET /api/reports/spaces` (class: `ReportControllerTests` and `ReportApiTest`)

| Input                       | Partition                            | Type | Expected (Status code behavior) | Test                                                                   |
|-----------------------------|--------------------------------------|------|---------------------------------|------------------------------------------------------------------------|
| placeId, no spaceId         | valid                                | V    | 200, every space                | `ReportControllerTests.returnsAReportForAllSpacesInThePlace`           |
| spaceId                     | a space in the place                 | V    | 200, one space                  | `ReportControllerTests.returnsDetailedMetricsForASingleSpace`          |
| placeId                     | doesn't exist                        | I    | 404                             | `ReportControllerTests.rejectsAnUnknownPlace`                          |
| spaceId                     | doesn't exist                        | I    | 404                             | `ReportControllerTests.rejectsAnUnknownSpace`                          |
| spaceId                     | belongs to another place             | I    | 400                             | `ReportControllerTests.rejectsASpaceThatBelongsToAnotherPlace`         |
| placeId, startDate, endDate | each one missing                     | I    | 400                             | `ReportApiTest.rejectsAMissingParameter` (parameterized over the 3)    |
| placeId / spaceId           | not a number                         | I    | 400                             | `ReportApiTest.rejectsNonNumericIds`                                   |
| startDate vs endDate        | start before end                     | V    | 200                             | `ReportControllerTests.returnsAReportForAllSpacesInThePlace`           |
| startDate vs endDate        | equal                                | I, B | 400                             | `ReportApiTest.rejectsAnInvalidDateRange` (parameterized)              |
| startDate vs endDate        | start after end                      | I    | 400                             | `ReportApiTest.rejectsAnInvalidDateRange`                              |
| startDate / endDate         | a date without a time (`2030-06-03`) | I    | 400                             | `ReportApiTest.rejectsAnInvalidDateRange`                              |
| window                      | shorter than one day                 | V, B | 200, counted as one day         | `ReportApiTest.treatsAShortWindowAsOneDay`                             |
| reservations                | none                                 | V    | 200, zeros and "N/A"            | `ReportControllerTests.returnsZeroMetricsForASpaceWithoutReservations` |
| reservations                | cancelled only                       | V    | 200, zeros                      | `ReportControllerTests.excludesCancelledReservationsFromTheReport`     |
| reservations                | one partly outside the window        | V    | 200, hours clipped              | `ReportApiTest.clipsAReservationToTheWindow`                           |
| place                       | has no spaces                        | V    | 200, `spaces: []`, revenue 0    | `ReportApiTest.reportsAPlaceWithNoSpaces`                              |
| utilization                 | booked more than available           | V    | capped at 100                   | `ReportApiTest.capsUtilizationAtOneHundred`                            |

### E12 `GET /api/bookers/{bookerId}` (class: `BookerApiTest.GetBooker`)

| Input    | Partition                                     | Type | Expected (Status code, behavior) | Test                                                    |
|----------|-----------------------------------------------|------|----------------------------------|---------------------------------------------------------|
| bookerId | a registered booker                           | V    | 200, id and name                 | `BookerApiTest.GetBooker.returnsARegisteredBooker`      |
| bookerId | not registered                                | I    | 404, "Booker not found: …"       | `BookerApiTest.GetBooker.returnsNotFoundForAnUnknownId` |
| bookerId | a registered id in different case (`BOOKER1`) | I    | 404 (ids are case sensitive)     | `BookerApiTest.GetBooker.idsAreCaseSensitive`           |

### E13 `POST /api/bookers` (class: `BookerApiTest.RegisterBooker`)

bookerId: required, 1 to 64 characters, only `A-Z a-z 0-9 . _ -`, not already taken. name: required, 1 to 100 characters.

| Input           | Partition                                           | Type | Expected (Status code, behavior) | Test                                                                                    |
|-----------------|-----------------------------------------------------|------|----------------------------------|-----------------------------------------------------------------------------------------|
| body            | valid                                               | V    | 201, saved                       | `BookerApiTest.RegisterBooker.registersANewBooker`                                      |
| body            | valid, then GET                                     | V    | 200 from GET (persistence)       | `BookerApiTest.RegisterBooker.aRegisteredBookerCanBeLookedUp`                           |
| body            | valid, then book a space                            | V    | 201 from booking                 | `BookerApiTest.RegisterBooker.aRegisteredBookerCanBookASpace`                           |
| bookerId        | 1 character; each allowed punctuation (`.` `_` `-`) | V, B | 201                              | `BookerApiTest.RegisterBooker.acceptsEveryAllowedCharacter` (parameterized)             |
| bookerId length | 64                                                  | V, B | 201                              | `BookerApiTest.RegisterBooker.acceptsABookerIdOfExactly64Characters`                    |
| bookerId length | 65                                                  | I, B | 400                              | `BookerApiTest.RegisterBooker.rejectsABookerIdOf65Characters`                           |
| bookerId        | space, `@`, `/`, non-ASCII letter, only spaces      | I    | 400                              | `BookerApiTest.RegisterBooker.rejectsABookerIdWithADisallowedCharacter` (parameterized) |
| bookerId        | empty (length 0) or missing                         | I, B | 400                              | `rejectsAnEmptyBookerId`, `rejectsAMissingBookerId`                                     |
| bookerId        | already taken                                       | I    | 409, original booker unchanged   | `BookerApiTest.RegisterBooker.rejectsATakenBookerIdAndKeepsTheOriginal`                 |
| bookerId        | a taken id in different case                        | V    | 201 (a different booker)         | `BookerApiTest.RegisterBooker.anIdThatDiffersOnlyInCaseIsADifferentBooker`              |
| name length     | 1 and 100                                           | V, B | 201                              | `BookerApiTest.RegisterBooker.acceptsANameOfOneAndOfExactly100Characters`               |
| name length     | 101                                                 | I, B | 400                              | `BookerApiTest.RegisterBooker.rejectsANameOf101Characters`                              |
| name            | empty, only spaces, or missing                      | I    | 400                              | `rejectsABlankName` (parameterized), `rejectsAMissingName`                              |
| body            | malformed JSON                                      | I    | 400                              | `BookerApiTest.RegisterBooker.rejectsMalformedJson`                                     |
| Content-Type    | not JSON                                            | I    | 415                              | `BookerApiTest.RegisterBooker.rejectsABodyThatIsNotJson`                                |
| body            | invalid                                             | I    | nothing saved                    | `BookerApiTest.RegisterBooker.aRejectedRegistrationSavesNothing`                        |

### E14 `POST /api/clients` (class: `ClientApiTest`)

name: required, 1 to 100 characters. The server generates clientId (a UUID) and createdAt.

| Input        | Partition                      | Type | Expected (Status code, behavior)           | Test                                                       |
|--------------|--------------------------------|------|--------------------------------------------|------------------------------------------------------------|
| body         | valid                          | V    | 201, UUID clientId, name, createdAt; saved | `ClientApiTest.registersAClientWithAGeneratedIdAndTime`    |
| name         | the same as an existing client | V    | 201, a different clientId                  | `ClientApiTest.twoClientsWithTheSameNameGetDifferentIds`   |
| body         | includes its own clientId      | V    | 201; the given id is ignored               | `ClientApiTest.aClientIdInTheBodyIsIgnored`                |
| name length  | 1 and 100                      | V, B | 201                                        | `ClientApiTest.acceptsANameOfOneAndOfExactly100Characters` |
| name length  | 101                            | I, B | 400                                        | `ClientApiTest.rejectsANameOf101Characters`                |
| name         | empty, only spaces, or missing | I    | 400                                        | `rejectsABlankName` (parameterized), `rejectsAMissingName` |
| body         | invalid                        | I    | nothing saved                              | `ClientApiTest.aRejectedRegistrationSavesNothing`          |
| body         | malformed JSON                 | I    | 400                                        | `ClientApiTest.rejectsMalformedJson`                       |
| Content-Type | not JSON                       | I    | 415                                        | `ClientApiTest.rejectsABodyThatIsNotJson`                  |
| method       | GET (no list endpoint)         | I    | 405                                        | `ClientApiTest.clientsCannotBeListed`                      |

## Multiple clients and persistent data

**Multiple clients** means several client instances (each registered through `POST /api/clients` and sending its own `X-Client-ID`) and several users (bookers) using the API at once or one after another, each seeing the right data. **Persistent data** means what one request saves is there for the next request, and survives the service restarting.

| Test                                                                          | Aspect                         | What it shows                                                                                                                                   | Status                                               |
|-------------------------------------------------------------------------------|--------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------|------------------------------------------------------|
| `ReservationControllerTests.listsOnlyReservationsBelongingToTheRequestedUser` | Multiple clients               | Two bookers' reservations are kept apart                                                                                                        | Exists                                               |
| `ReservationApiTest.ModifyReservation.rejectsAModificationByAnotherBooker`    | Multiple clients               | One booker can't change another's reservation                                                                                                   | Exists                                               |
| `ReservationApiTest.CreateReservation.rejectsAnOverlappingReservation`        | Multiple clients + persistence | A slot saved by one request blocks the next                                                                                                     | Exists                                               |
| `ReservationApiTest.BookingLifecycle.searchBookModifyCancelSearchAgain`       | Persistence                    | Through HTTP only: search finds a space, booking it removes it from search, modifying moves it, cancelling brings it back                       | Written                                              |
| `ReservationApiTest.BookingLifecycle.secondClientSeesFirstClientsBooking`     | Multiple clients               | Booker A books; booker B's identical request gets 409; B's list stays empty; A's list shows it                                                  | Written                                              |
| `BookerApiTest.RegisterBooker.rejectsATakenBookerIdAndKeepsTheOriginal`       | Multiple clients               | One client can't take, or overwrite, a bookerId another client registered                                                                       | Written                                              |
| `BookerApiTest.RegisterBooker.aRegisteredBookerCanBookASpace`                 | Persistence                    | A booker registered by one request can book in the next                                                                                         | Written                                              |
| `ClientApiTest.twoClientsWithTheSameNameGetDifferentIds`                      | Multiple clients               | Each client app gets its own id, even with the same name                                                                                        | Written                                              |
| `ReservationApiTest.BookingLifecycle.twoClientInstancesAreToldApartButShareData` | Multiple clients + persistence | Two registered client instances: each booking records the instance that made it (`createdByClientId`); B's overlapping request is refused because A's booking is saved; a booker can cancel from a different instance | Written |
| `WebLayerIntegrationTest.ErrorResponses.unauthorized`                         | Multiple clients               | A request from an unregistered client instance is refused with a 401 problem-details response                                                  | Written |

## Running in CI

All API tests run on H2. 
