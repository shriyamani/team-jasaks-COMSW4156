package com.jasaks.controller;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jasaks.model.Place;
import com.jasaks.model.Space;
import com.jasaks.support.ApiTestBase;
import java.time.LocalTime;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * API tests for GET /api/reports/spaces.
 * The fixture place is open 08:00 to 20:00, with 12 available hours a day.
 */
class ReportApiTest extends ApiTestBase {

    private MockHttpServletRequestBuilder report(final Place at,
                                                 final String start,
                                                 final String end) {
        return get("/api/reports/spaces")
                .param("placeId", at.getPlaceId().toString())
                .param("startDate", start)
                .param("endDate", end);
    }

    /** Invalid partition tests for missing values for placeId, startDate and endDate. */
    @ParameterizedTest(name = "without {0}")
    @ValueSource(strings = {"placeId", "startDate", "endDate"})
    void rejectsAMissingParameter(final String missing) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/reports/spaces");
        if (!missing.equals("placeId")) {
            request.param("placeId", place.getPlaceId().toString());
        }
        if (!missing.equals("startDate")) {
            request.param("startDate", "2030-06-03T00:00");
        }
        if (!missing.equals("endDate")) {
            request.param("endDate", "2030-06-04T00:00");
        }
        mvc.perform(request).andExpect(status().isBadRequest());
    }

    /** Invalid partition test for placeId and spaceId of non-numeric value. */
    @Test
    void rejectsNonNumericIds() throws Exception {
        mvc.perform(get("/api/reports/spaces").param("placeId", "abc")
                        .param("startDate", "2030-06-03T00:00")
                        .param("endDate", "2030-06-04T00:00"))
                .andExpect(status().isBadRequest());
        mvc.perform(report(place, "2030-06-03T00:00", "2030-06-04T00:00")
                        .param("spaceId", "abc"))
                .andExpect(status().isBadRequest());
    }

    /** Invalid boundary partition for startDate and endDate inputs, including
     *  startDate equals endDate, startDate after endDate and startDate/endDate with no time.
     */
    @ParameterizedTest(name = "{0} to {1}")
    @CsvSource({
            "2030-06-03T10:00, 2030-06-03T10:00",
            "2030-06-04T00:00, 2030-06-03T00:00",
            "2030-06-03, 2030-06-04"})
    void rejectsAnInvalidDateRange(final String start, final String end)
            throws Exception {
        mvc.perform(report(place, start, end))
                .andExpect(status().isBadRequest());
    }

    /** Valid boundary partition for short window for generated report. */
    @Test
    void treatsAShortWindowAsOneDay() throws Exception {
        saveReservation(booker1, room, at("10:00"), at("12:00"));

        mvc.perform(report(place, "2030-06-03T09:00", "2030-06-03T13:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.spaces[0].utilizationPercentage")
                        .value(16.67));
    }

    /** Valid partition for reservations outside the requested report window. */
    @Test
    void clipsAReservationToTheWindow() throws Exception {
        saveReservation(booker1, room, at("10:00"), at("12:00"));

        mvc.perform(report(place, "2030-06-03T11:00", "2030-06-04T00:00"))
                .andExpect(jsonPath("$.spaces[0].totalReservations").value(1))
                .andExpect(jsonPath("$.spaces[0].totalBookedHours").value(1.0))
                .andExpect(jsonPath("$.spaces[0].peakBookingHour")
                        .value("11:00"));
    }

    /** Valid partition for reporting a place with no registered spaces. */
    @Test
    void reportsAPlaceWithNoSpaces() throws Exception {
        Place empty = savePlace("API Empty Hall", LocalTime.of(8, 0),
                LocalTime.of(20, 0), 50);

        mvc.perform(report(empty, "2030-06-03T00:00", "2030-06-04T00:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.spaces", hasSize(0)))
                .andExpect(jsonPath("$.totalRevenue").value(0));
    }

    /** Valid partition for utilizationPercentage above 100 percent. */
    @Test
    void capsUtilizationAtOneHundred() throws Exception {
        // Open only 2 hours a day, with 4 hours booked (saved directly,
        // since the API wouldn't allow it).
        Place shortHours = savePlace("API Short Hours Hall",
                LocalTime.of(8, 0), LocalTime.of(10, 0), 50);
        Space booth = saveSpace(shortHours, "Booth", 2, "10.00", Set.of());
        saveReservation(booker1, booth, at("08:00"), at("12:00"));

        mvc.perform(report(shortHours, "2030-06-03T00:00", "2030-06-04T00:00"))
                .andExpect(jsonPath("$.spaces[0].utilizationPercentage")
                        .value(100.0));
    }
}
