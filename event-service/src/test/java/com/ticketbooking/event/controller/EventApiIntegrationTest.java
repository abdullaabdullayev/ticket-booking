package com.ticketbooking.event.controller;

import com.ticketbooking.event.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EventApiIntegrationTest extends IntegrationTest {

    @Test
    void createsDraftEventWithPricePerZone() throws Exception {
        UUID hallId = createHall(createVenue("Baku"));

        mvc.perform(post("/api/v1/events").contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(hallId, daysFromNow(30), Duration.ofHours(3))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.venue.city").value("Baku"))
                .andExpect(jsonPath("$.hallId").value(hallId.toString()))
                .andExpect(jsonPath("$.prices.VIP").value(120.00))
                .andExpect(jsonPath("$.prices.STANDARD").value(40.00));
    }

    @Test
    void everyZoneOfTheHallNeedsAPrice() throws Exception {
        UUID hallId = createHall(createVenue("Baku"));
        String body = eventJson(hallId, daysFromNow(30), Duration.ofHours(2))
                .replace("\"VIP\": 120.00, ", "");

        mvc.perform(post("/api/v1/events").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PRICE_MISSING"))
                .andExpect(jsonPath("$.missingZones[0]").value("VIP"));
    }

    @Test
    void priceForUnknownZoneIsRejected() throws Exception {
        UUID hallId = createHall(createVenue("Baku"));
        String body = eventJson(hallId, daysFromNow(30), Duration.ofHours(2))
                .replace("\"VIP\": 120.00", "\"VIP\": 120.00, \"BALCONY\": 10.00");

        mvc.perform(post("/api/v1/events").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("UNKNOWN_ZONE"))
                .andExpect(jsonPath("$.unknownZones[0]").value("BALCONY"));
    }

    @Test
    void unsupportedCurrencyIsRejected() throws Exception {
        UUID hallId = createHall(createVenue("Baku"));
        String body = eventJson(hallId, daysFromNow(30), Duration.ofHours(2)).replace("\"AZN\"", "\"JPY\"");

        mvc.perform(post("/api/v1/events").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_CURRENCY"));
    }

    @Test
    void eventInThePastIsRejected() throws Exception {
        UUID hallId = createHall(createVenue("Baku"));

        mvc.perform(post("/api/v1/events").contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(hallId, daysFromNow(-1), Duration.ofHours(2))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SCHEDULE"));
    }

    @Test
    void overlappingEventInSameHallIsRejectedUntilTheFirstIsCancelled() throws Exception {
        UUID hallId = createHall(createVenue("Baku"));
        Instant start = daysFromNow(40);
        UUID first = createEvent(hallId, start);
        String overlapping = eventJson(hallId, start.plus(Duration.ofHours(2)), Duration.ofHours(2));

        mvc.perform(post("/api/v1/events").contentType(MediaType.APPLICATION_JSON).content(overlapping))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("HALL_OCCUPIED"));

        mvc.perform(post("/api/v1/events/" + first + "/cancel")).andExpect(status().isOk());

        mvc.perform(post("/api/v1/events").contentType(MediaType.APPLICATION_JSON).content(overlapping))
                .andExpect(status().isCreated());
    }

    @Test
    void backToBackEventsDoNotOverlap() throws Exception {
        UUID hallId = createHall(createVenue("Baku"));
        Instant start = daysFromNow(50);
        createEvent(hallId, start);

        // the first one ends exactly when this one starts: [start, end) ranges do not overlap
        mvc.perform(post("/api/v1/events").contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(hallId, start.plus(Duration.ofHours(3)), Duration.ofHours(2))))
                .andExpect(status().isCreated());
    }

    @Test
    void publishLifecycle() throws Exception {
        UUID eventId = createEvent(createHall(createVenue("Baku")), daysFromNow(20));

        mvc.perform(post("/api/v1/events/" + eventId + "/publish"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        mvc.perform(post("/api/v1/events/" + eventId + "/publish"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EVENT_NOT_DRAFT"));

        mvc.perform(post("/api/v1/events/" + eventId + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void searchListsOnlyPublishedEventsInStartOrder() throws Exception {
        String city = uniqueCity();
        UUID venueId = createVenue(city);
        UUID later = createEvent(createHall(venueId), daysFromNow(60));
        UUID sooner = createEvent(createHall(venueId), daysFromNow(10));
        createEvent(createHall(venueId), daysFromNow(15)); // stays a draft
        mvc.perform(post("/api/v1/events/" + later + "/publish")).andExpect(status().isOk());
        mvc.perform(post("/api/v1/events/" + sooner + "/publish")).andExpect(status().isOk());

        mvc.perform(get("/api/v1/events").param("city", city.toUpperCase()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].id").value(sooner.toString()))
                .andExpect(jsonPath("$.content[1].id").value(later.toString()))
                .andExpect(jsonPath("$.content[0].city").value(city));

        mvc.perform(get("/api/v1/events").param("city", city).param("from", daysFromNow(30).toString()))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(later.toString()));

        mvc.perform(get("/api/v1/events").param("city", city).param("type", "MOVIE"))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void seatMapListsSeatsWithZonePrices() throws Exception {
        UUID eventId = createEvent(createHall(createVenue("Baku")), daysFromNow(25));

        mvc.perform(get("/api/v1/events/" + eventId + "/seat-map"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currency").value("AZN"))
                .andExpect(jsonPath("$.zones", hasSize(2)))
                .andExpect(jsonPath("$.zones[1].zone").value("VIP"))
                .andExpect(jsonPath("$.zones[1].price").value(120.00))
                .andExpect(jsonPath("$.zones[1].seats").value(4))
                .andExpect(jsonPath("$.seats", hasSize(16)));
    }

    @Test
    void unknownEventIsNotFound() throws Exception {
        mvc.perform(get("/api/v1/events/" + UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("EVENT_NOT_FOUND"));
    }
}
