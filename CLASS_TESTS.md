# Part 1: Class tests

This is documentation of the class and integration tests.It lists which classes need a class test, what each class test checks, and where the code is.

There are two kinds of "repositories" here:

- **The real repositories** are the interfaces in `src/main/java/com/jasaks/repository/`. Spring turns them into database queries when the app runs. They already exist, and nothing here changes them.
- **The in-memory repositories** are all in one test file, `src/test/java/com/jasaks/support/InMemoryRepositories.java`. It holds five nested classes, `Reservations`, `Spaces`, `Places`, `Bookers` and `Clients`, which stand in for the five real ones during class tests. It isn't a folder of separate files.

Every class test is tagged `@Tag("class")`, so `mvn test -Dgroups=class` runs just these.

### support/InMemoryRepositories.java

This file holds no tests. It provides `Reservations`, `Spaces`, `Places`, `Bookers` and `Clients`, which store entities in a map and answer the queries the services use. `fake(SomeRepository.class, impl)` turns one of them into a repository the service accepts. If a service calls a repository method that isn't faked, the test fails with "is not faked" instead of silently returning null.

The query methods copy the rules of the real JPQL queries. `ReservationRepositoryTest` checks the real queries against a database, so if a query changes, change its copy here too.

### model/ReservationClassTest.java

Units together: constructor, `onCreate`, the setters, `cancel`.

| Test                                                 | What it checks                                                                                                                                                                                       |
|------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `Lifecycle` (5 ordered steps)                        | Book, save, move to a longer window at a higher price, then cancel with a refund that was too high for the old price but fits the new one. A second cancel fails and keeps the first refund and time |
| `lowerPriceAfterAModifyMakesTheOldFullRefundInvalid` | `cancel` validates against the current price, not the original                                                                                                                                       |
| `aFailedCancelLeavesTheBookingUsable`                | A rejected refund changes nothing, so the booking can still be modified and cancelled                                                                                                                |
| `aCompletedBookingCannotBeCancelled`                 | COMPLETED is a dead end, like CANCELLED                                                                                                                                                              |
| `settersAreRefusedAfterCancellation`                 | The entity does not allow a cancelled booking's price to drop below its refund                                                                                                                       |

### service/ReservationServiceClassTest.java

Units together: `createReservation`, `modifyReservation`, `listUserReservations`, `cancelReservation`, plus the private checks, pricing and refund logic.

| Test                                                     | What it checks                                                                                                                                                                                                                                                                                                          |
|----------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `Lifecycle` (9 ordered steps)                            | Karin books; only Karin's list shows it; Shriya can't book an overlapping slot (409) or modify Karin's booking (403); Karin moves it later and it's repriced; Shriya books the freed slot; Karin cancels for 25.00 back; the cancelled booking can't be modified or cancelled again (409); the freed slot can be booked |
| `movingToAnotherSpaceRechecksThatSpacesCapacityAndPrice` | Moving to a smaller room fails on capacity, then succeeds with a smaller group at the new room's rate                                                                                                                                                                                                                   |
| `aBookingOnlyConflictsWithOtherBookingsNotItself`        | Extending into another booking fails; shrinking inside your own window succeeds                                                                                                                                                                                                                                         |

### service/SpaceServiceClassTest.java

Units together: `createSpace`, `getSpace`, `getSpaces`, `updateSpace`, `deleteSpace`, `findAvailableSpaces`, `findPlaceIdByName`.

| Test                                                       | What it checks                                                                                      |
|------------------------------------------------------------|-----------------------------------------------------------------------------------------------------|
| `aCreatedSpaceCanBeReadListedAndFoundBySearch`             | A new space shows up in get, list and search; amenities match regardless of case; estPrice is right |
| `searchUsesTheValuesFromTheLatestUpdate`                   | After an update, search uses the new capacity, amenities and rate                                   |
| `movingASpaceToAnotherPlaceChangesWhereItIsListedAndFound` | Updating the place moves the space between lists and searches                                       |
| `aBookingHidesTheSpaceFromSearchAndBlocksDeletion`         | A booked slot drops out of search (a touching window doesn't), and delete fails with 409            |
| `aCancelledBookingFreesTheSlotButStillBlocksDeletion`      | A cancelled booking frees the slot but still blocks delete, so refund records are kept              |
| `aDeletedSpaceIsGoneFromEveryRead`                         | After delete, get and update give 404, and list and search are empty                                |
| `searchByPlaceNameFindsThePlaceTheSpacesWereCreatedIn`     | The name lookup and search agree                                                                    |

### service/BookerServiceClassTest.java

`registerBooker` and `getBooker` called in sequence on one in-memory `Bookers`. Like the real repository with a `Persistable` booker, `Bookers.saveAndFlush` refuses a new booker whose id is taken instead of overwriting it.

| Test                                                   | What it checks                                                                                                                                                                                        |
|--------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `aRegisteredBookerCanBeLookedUp`                       | Register returns the id and name, and get returns the same                                                                                                                                            |
| `anUnknownIdIsNotFoundUntilItIsRegistered`             | Get gives 404 "Booker not found: janice"; after registering, it finds the booker                                                                                                                      |
| `registeringATakenIdIsAConflictAndKeepsTheFirstBooker` | The second registration gives 409 "Booker already exists: janice", and the first name is kept                                                                                                         |
| `idsAreCaseSensitive`                                  | "janice" and "Janice" are two bookers                                                                                                                                                                 |
| `losingARaceAtTheDatabaseIsStillAConflict`             | The id looks free but the save fails with a duplicate key (two requests at once); the service still gives 409, with the database error as the cause. The real race is in `ConcurrentRegistrationTest` |

### service/ReportServiceClassTest.java

Units together: `generateSpaceReport`, `calculateMetricsForSpace`, `calculateDailyOperatingHours`, `findPeakKey`, `roundDouble`.

The test loads one week (Mon 2030-06-03 to Mon 2030-06-10) at a place open 08:00 to 16:00, so each space has 56 available hours. Room A has 4 active bookings and 1 cancelled one, Room B has one booking that starts before the week, and Room C has none. Every expected value is worked out by hand in a comment beside it.

| Test                                                | What it checks                                                                                                                         |
|-----------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------|
| `roomAMetricsMatchTheHandWorkedValues`              | All 9 metrics for Room A: 8 hours, 14.29% utilization, peak 09:00 on Monday, 160.00 revenue                                            |
| `aBookingThatStartsBeforeTheWindowIsClippedToIt`    | Only the 2 hours inside the week count, and the peak uses the clipped start. **Documents current behavior:** revenue is the full price |
| `aSpaceWithNoBookingsReportsZerosAndNoPeak`         | Zeros and "N/A"                                                                                                                        |
| `thePlaceTotalIsTheSumOfItsSpaces`                  | 190.00 = 160.00 + 30.00 + 0                                                                                                            |
| `aSingleSpaceReportMatchesThatSpaceInTheFullReport` | The one-space path and the all-spaces path give identical metrics                                                                      |
| `aNewBookingChangesTheNextReport`                   | A booking added between reports shows up in the next one                                                                               |
| `onATieTheEarliestHourAndDateWin`                   | Peak tie-break                                                                                                                         |
| `utilizationUsesEachPlacesOwnOpeningHours`          | Overnight hours (22:00 to 06:00 is 8 hours) and open equal to close (24 hours)                                                         |

## Things to know

- **Dates are in 2030.** `ReservationService` reads the real clock for "must be in the future" and refund rules. Far-future dates keep these tests stable.
- **Ordered steps.** The two `Lifecycle` groups run in order and share one object, which is what a lifecycle test is for. If one step fails, the later steps fail too, so fix the first failure first. Every other test builds fresh data and runs in any order.

---

# Part 2: Integration tests

Class tests swap the repositories for in-memory stand-ins. Integration tests put the real pieces back: Spring wires the beans, the repositories run real queries, and in the external tests the database is real PostgreSQL. A class test asks "do this class's methods work together?" An integration test asks "do these classes, or our code and an outside resource, work together?"

| Kind     | Tag                   | Runs on                                                                                    | Files                                               | Tests |
|----------|-----------------------|--------------------------------------------------------------------------------------------|-----------------------------------------------------|-------|
| Internal | `@Tag("integration")` | H2, in a transaction that is rolled back                                                   | 3 files, 10 nested classes                          | 33    |
| External | `@Tag("external")`    | Postgres 16 in Docker (Testcontainers)                                                     | 4 files, plus the existing `JasaksApplicationTests` | 53    |

```
mvn test -Dgroups=integration   # internal only
mvn test -Dgroups=external      # external only (needs Docker)
```

The test counts include each parameterized case. 

## Internal integration tests

All in `src/test/java/com/jasaks/integration/internal/`. Each is `@SpringBootTest` + `@Transactional`.

### ServiceRepositoryIntegrationTest

One service with the real repositories it calls. The service's rules meet the real queries rather than stubs.

**`ReservationServiceWithRepositories`**: `ReservationService` + `ReservationRepository`, `BookerRepository`, `SpaceRepository`

| Test                                                    | What it checks                                                                                                                        |
|---------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------|
| `aCreatedReservationIsSavedWithItsPriceAndCreationTime` | The saved row has the computed price (4 people, 2 h at 20.00 = 40.00), CONFIRMED status, and a createdAt set by `@PrePersist`         |
| `aCancelledReservationDoesNotBlockANewBooking`          | After a cancel, the real `hasOverlap` query ignores the cancelled row and the same slot can be booked                                 |
| `anActiveReservationBlocksAnOverlappingOne`             | An overlapping booking is refused with 409 by the real query                                                                          |
| `modifyDoesNotConflictWithItself`                       | Shrinking a booking inside its own window works (the real `hasOverlapExcluding` skips its own id), and the new price (30.00) is saved |
| `anUnknownBookerIsRejectedByTheRealLookup`              | An id with no row in `bookers` gives 404                                                                                              |

**`SpaceServiceWithRepositories`**: `SpaceService` + `SpaceRepository`, `PlaceRepository`, `ReservationRepository`

| Test                                                | What it checks                                                                                                            |
|-----------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------|
| `aSavedReservationBlocksDeletingTheSpace`           | Delete gives 409 and the space is still in the database                                                                   |
| `aSpaceWithoutReservationsIsDeletedFromTheDatabase` | Delete removes the row                                                                                                    |
| `searchLeavesOutASpaceWithASavedReservation`        | Of two rooms, search returns only the one with no booking                                                                 |
| `amenitiesSavedOnCreateAreMatchedBySearch`          | Amenities saved as "WiFi", "Projector" are found by a search for "projector", "WIFI"; a room with only "wifi" is left out |

**`ReportServiceWithRepositories`**: `ReportService` + `PlaceRepository`, `SpaceRepository`, `ReservationRepository`

| Test                                   | What it checks                                                                                                                         |
|----------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------|
| `reportsOnSavedReservations`           | Two rooms, three saved bookings: total revenue 100.00; Room A has 2 bookings, 4 hours, 50% utilization (4 of 8 open hours), peak 09:00 |
| `cancelledRowsInTheDatabaseAreLeftOut` | A cancelled row is not counted in bookings or revenue                                                                                  |

**`BookerServiceWithRepositories`**: `BookerService` + `BookerRepository`

| Test                                                 | What it checks                                                                                    |
|------------------------------------------------------|---------------------------------------------------------------------------------------------------|
| `aRegisteredBookerIsSavedAndReadBackFromTheDatabase` | After clearing the persistence context, the repository and `getBooker` both return the saved name |
| `aTakenIdIsRefusedAndTheSavedBookerIsUnchanged`      | Registering a taken id gives 409, and the saved name doesn't change                               |

**`ClientServiceWithRepositories`**: `ClientService` + `ClientRepository`

| Test                                                | What it checks                                                                  |
|-----------------------------------------------------|---------------------------------------------------------------------------------|
| `aRegisteredClientIsSavedWithItsGeneratedIdAndTime` | The clientId in the response finds the saved row, with its name and a createdAt |
| `eachRegistrationGetsItsOwnRow`                     | Two registrations with the same name give two ids and two rows                  |

### CrossServiceFlowTest

Two services that never call each other but share rows. One writes, the other reads.

**`SearchThenBooking`**: `SpaceService` and `ReservationService`

| Test                                                       | What it checks                                                                                                                                                                                                               |
|------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `aSpaceFoundBySearchCanBeBookedAtTheQuotedPrice` (4 cases) | A space search returns can be booked, the booking costs exactly what search quoted, and search stops returning it. Cases: 10:00 to 12:00 at 20.00, 20 minutes at 10.00, 09:15 to 11:00 at 17.50, and 08:00 to 20:00 at 33.33 |

**`BookingThenReport`**: `ReservationService` and `ReportService`

| Test                                                 | What it checks                                                        |
|------------------------------------------------------|-----------------------------------------------------------------------|
| `theReportReflectsBookingsMadeThroughTheService`     | Two bookings show as 2 reservations, 3 hours, 60.00                   |
| `aModifiedBookingIsReportedWithItsNewWindowAndPrice` | A booking extended from 1 to 3 hours is reported at 3 hours and 60.00 |
| `aCancelledBookingDropsOutOfTheReport`               | After a cancel: 1 reservation, 20.00, and the peak moves to 13:00     |

**`RegisterThenBook`**: `BookerService` and `ReservationService`

| Test                                               | What it checks                                                                             |
|----------------------------------------------------|--------------------------------------------------------------------------------------------|
| `anUnregisteredBookerCanBookOnceRegistered`        | Booking as an unregistered id gives 404; after `registerBooker`, the same request succeeds |
| `eachRegisteredBookerSeesOnlyTheirOwnReservations` | Of two registered bookers, only the one who booked sees a reservation                      |

### WebLayerIntegrationTest

Our services and DTOs together with Spring MVC and JPA's lazy loading.

**`ResponseMapping`**: `ReservationResponse.from`, `SpaceResponse.from` + entities loaded by JPA

| Test                                    | What it checks                                                                                                                        |
|-----------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------|
| `mapsAReservationLoadedFromTheDatabase` | A reservation read back after clearing the persistence context maps every field, including the lazily loaded booker id and space name |
| `mapsASpaceWithItsPlaceAndAmenities`    | A space read back maps its place id and name, its amenities and its rate                                                              |

**`ErrorResponses`**: the services + Spring MVC's error handling (ProblemDetail)

| Test                                        | What it checks                                                                              |
|---------------------------------------------|---------------------------------------------------------------------------------------------|
| `badRequest`                                | End before start: 400, `application/problem+json`, detail "endTime must be after startTime" |
| `forbidden`                                 | Cancelling someone else's booking: 403, detail "You cannot cancel this reservation"         |
| `notFound`                                  | Unknown space: 404, detail "Space not found: 999999"                                        |
| `conflict`                                  | Deleting a booked space: 409, detail "Space … has reservations and cannot be deleted"       |
| `unprocessable`                             | Search outside opening hours: 422                                                           |
| `validationFailureIsAProblemToo`            | A Bean Validation failure is also a ProblemDetail body                                      |
| `malformedJsonIsABadRequestNotAServerError` | Broken JSON gives 400, not 500                                                              |
| `unauthorized`                              | Cancelling with an unregistered `X-Client-ID`: 401, `application/problem+json`, detail "Unknown client: not-registered" |

## Reuse of unit and API tests

Several class and integration tests re-run a scenario that a unit or API test already covers, but with the test doubles replaced by real objects. The unit test checks the service's logic against a mocked answer; the reused test checks that the real collaborator gives that answer.

| Scenario | Unit / API test (with test doubles) | Reused with real objects | What is swapped in |
|---|---|---|---|
| Overlapping booking is refused | `ReservationServiceTest.testCreateRejectsOverlap` (Mockito `hasOverlap` returns true) | `ServiceRepositoryIntegrationTest.anActiveReservationBlocksAnOverlappingOne`, `ReservationRepositoryTest.HasOverlap` | The real `hasOverlap` JPQL query on H2, then on Postgres |
| A booking doesn't conflict with itself | `ReservationServiceTest.testModifyRejectsOverlap` (checks `hasOverlapExcluding` gets the id), `ReservationApiTest.ModifyReservation.shrinkingItsOwnWindowDoesNotConflictWithItself` | `ServiceRepositoryIntegrationTest.modifyDoesNotConflictWithItself`, `ReservationServiceClassTest.aBookingOnlyConflictsWithOtherBookingsNotItself` | The real `hasOverlapExcluding` query; the in-memory `Reservations` |
| A cancelled booking frees its slot | `ReservationApiTest.CreateReservationBoundaries.acceptsASlotFreedByACancellation` | `ServiceRepositoryIntegrationTest.aCancelledReservationDoesNotBlockANewBooking`, `ReservationRepositoryTest.HasOverlap.cancelledReservationIsIgnored` | Calls the service directly with real repositories, then the query on Postgres |
| Unknown booker is rejected | `ReservationServiceTest.testCreateRejectsMissingBooker` (mocked `findById` returns empty) | `ServiceRepositoryIntegrationTest.anUnknownBookerIsRejectedByTheRealLookup` | The real `BookerRepository` |
| A space with reservations can't be deleted | `SpaceServiceTest.testDeleteSpaceWithReservationsThrowsConflict` | `ServiceRepositoryIntegrationTest.aSavedReservationBlocksDeletingTheSpace`, `SpaceServiceClassTest.aBookingHidesTheSpaceFromSearchAndBlocksDeletion` | Real and in-memory repositories |
| Amenity matching ignores case | `SpaceServiceTest.testSearchNormalizesAmenityCase` | `ServiceRepositoryIntegrationTest.amenitiesSavedOnCreateAreMatchedBySearch` | Amenities saved to and read from the real `space_amenities` table |
| A taken booker id is a conflict | `BookerServiceTest.testRegisterDuplicateIdThrowsConflict`, `BookerApiTest.RegisterBooker.rejectsATakenBookerIdAndKeepsTheOriginal` | `BookerServiceClassTest.registeringATakenIdIsAConflictAndKeepsTheFirstBooker`, `ServiceRepositoryIntegrationTest.aTakenIdIsRefusedAndTheSavedBookerIsUnchanged`, `ConcurrentRegistrationTest` | In-memory `Bookers`, the real repository, then two real threads on Postgres |
| Two clients with the same name get different ids | `ClientServiceTest.testDuplicateNameCreatesSeparateClients`, `ClientApiTest.twoClientsWithTheSameNameGetDifferentIds` | `ServiceRepositoryIntegrationTest.eachRegistrationGetsItsOwnRow` | The real `ClientRepository` |
| Only one of two bookings for one slot succeeds | `ReservationApiTest.CreateReservation.rejectsAnOverlappingReservation` (one after the other) | `DoubleBookingTest.onlyOneOfTwoSimultaneousBookingsSucceeds` | Two real threads at the same time on Postgres, with the space row lock |
| Error codes reach the caller as problem details | API tests for 400/401/403/404/409/422 | `WebLayerIntegrationTest.ErrorResponses` | Real services and repositories behind Spring MVC's error handling |

## External integration tests

All in `src/test/java/com/jasaks/integration/external/`. The database tests use `@Import(PostgresContainerConfig.class)` and `ddl-auto=create-drop`.

### ReservationRepositoryTest

`ReservationRepository`'s queries on Postgres. The in-memory `Reservations` in Part 1 copies these rules, so this file is what keeps the class tests honest.

| Nested class                     | Tests                                                                                                                                                                                                                                                            | What it checks                                                                                                                                                                                                                                                                         |
|----------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `HasOverlap`                     | `overlappingWindowsConflict` (6 cases), `separateWindowsDoNotConflict` (4 cases), `cancelledReservationIsIgnored`, `reservationOnAnotherSpaceIsIgnored`, `sameTimeOnAnotherDayDoesNotConflict`, `completedReservationStillConflicts`, `emptySpaceNeverConflicts` | Against a 10:00 to 12:00 booking: inside, around, partly over and exactly equal windows conflict, including 11:59 to 12:30; touching windows (12:00 to 13:00, 08:00 to 10:00) and separate ones don't. Cancelled rows, other spaces and other days are ignored; COMPLETED still counts |
| `HasOverlapExcluding`            | `reservationDoesNotConflictWithItself`, `otherReservationsStillConflict`, `cancelledReservationIsIgnored`                                                                                                                                                        | The excluded id is skipped, and only that one                                                                                                                                                                                                                                          |
| `HasOverlapExcludingOtherIds`    | `unknownIdExcludesNothing`, `excludingAReservationOnAnotherSpaceStillConflicts`                                                                                                                                                                                  | Excluding an id that isn't there, or is on another space, changes nothing                                                                                                                                                                                                              |
| `FindActiveReservationsInWindow` | `returnsOnlyActiveReservationsInWindow`, `emptyWhenNothingInWindow`, `includesAReservationThatCoversTheWholeWindow`, `includesCompletedReservations`                                                                                                             | The rows the report reads: non-cancelled bookings that overlap the window                                                                                                                                                                                                              |
| `FindByBookerBookerId`           | `returnsOnlyThatBookersReservations`, `emptyForABookerWithoutReservations`                                                                                                                                                                                       | The rows the list endpoint reads                                                                                                                                                                                                                                                       |
| `ExistsBySpaceSpaceId`           | `trueOnlyForASpaceWithReservations`, `countsCancelledReservations`                                                                                                                                                                                               | Counts any reservation, cancelled ones too                                                                                                                                                                                                                                             |
| `DeletingASpace`                 | `onlyNonCancelledReservationsAreActive`, `deletesOnlyThatSpacesReservations`                                                                                                                                                                                     | `hasActiveReservations` and `deleteBySpaceSpaceId`                                                                                                                                                                                                                                     |
| `ColumnMapping`                  | `savedReservationReadsBackTheSame`, `cancellationIsStored`, `statusIsStoredAsItsName`, `startTimeIsRequired`                                                                                                                                                     | Every column reads back as saved; money keeps 2 decimals; status is stored as text; a missing start time is refused                                                                                                                                                                    |

### PostgresRepositoryTest

The other repositories and how their entities are stored. Each test saves the places "Butler Library" and "Lerner Hall" first.

**`PlaceLookupByName`**: the JPQL in `PlaceRepository.findIdByName`

| Test                                   | What it checks                                                                  |
|----------------------------------------|---------------------------------------------------------------------------------|
| `findsTheIdForAnExactName`             | "Butler Library" finds its id                                                   |
| `returnsNullForAnUnknownName`          | "Nowhere" gives null                                                            |
| `matchingIsCaseSensitiveAndExact`      | "butler library", "Butler" and "Butler Library " (trailing space) all give null |
| `aSecondPlaceWithTheSameNameIsRefused` | Postgres refuses a second "Butler Library"                                      |

**`SpaceStorage`**: `SpaceRepository.findByPlacePlaceId` and the amenities table

| Test                                           | What it checks                                           |
|------------------------------------------------|----------------------------------------------------------|
| `findByPlaceReturnsOnlyThatPlacesSpaces`       | Spaces at Lerner Hall aren't returned for Butler Library |
| `findByPlaceIsEmptyForAPlaceWithNoSpaces`      | Empty list, not null                                     |
| `amenitiesAndRateReadBackTheSame`              | Amenities, 25.50 rate and place come back as saved       |
| `replacingAmenitiesRewritesTheCollectionTable` | Replacing the set leaves exactly the new rows            |
| `deletingASpaceRemovesItsAmenityRows`          | No rows left behind in `space_amenities`                 |

**`BookerAndClientStorage`**: `BookerRepository`, `ClientRepository`, and `Booker` as a `Persistable`

| Test                                           | What it checks                                                                                                                             |
|------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------|
| `aNewBookerWithATakenIdIsRefusedByTheDatabase` | A new `Booker` with a taken id is an insert that the primary key refuses (`DataIntegrityViolationException`), not a merge over the old row |
| `aBookerReadBackIsNotNewAndCanBeRenamed`       | A loaded booker has `isNew()` false, so saving it after `setName` updates the one row                                                      |
| `bookerIdsAreCaseSensitiveInTheDatabase`       | "janice" and "Janice" are two rows                                                                                                               |
| `aClientReadsBackWithItsIdNameAndCreationTime` | Name and createdAt read back; createdAt within half a microsecond, because Postgres rounds to microseconds                                 |

### DoubleBookingTest and ConcurrentRegistrationTest

Not `@Transactional`: each thread must commit for real, so each test deletes what it made afterwards.

| Test                                                                                     | What it checks                                                                                                                 |
|------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------|
| `DoubleBookingTest.onlyOneOfTwoSimultaneousBookingsSucceeds`                             | Ten times, two threads book the same slot at once; each slot ends with exactly one CONFIRMED booking.                          |
| `ConcurrentRegistrationTest.oneOfTwoSimultaneousRegistrationsWinsAndTheOtherIsAConflict` | Ten times, two threads register the same booker id at once; one gets the booker, the other 409 (never 500), and one row exists |

