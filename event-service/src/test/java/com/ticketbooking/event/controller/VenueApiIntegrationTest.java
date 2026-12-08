package com.ticketbooking.event.controller;

import com.ticketbooking.event.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class VenueApiIntegrationTest extends IntegrationTest {

    @Test
    void createsHallAndGeneratesSeatsRowByRow() throws Exception {
        UUID venueId = createVenue("Baku");
        UUID hallId = createHall(venueId);

        mvc.perform(get("/api/v1/halls/" + hallId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.venueId").value(venueId.toString()))
                .andExpect(jsonPath("$.capacity").value(16))
                .andExpect(jsonPath("$.zones[0].zone").value("STANDARD"))
                .andExpect(jsonPath("$.zones[0].seats").value(12))
                .andExpect(jsonPath("$.zones[1].zone").value("VIP"))
                .andExpect(jsonPath("$.zones[1].seats").value(4));

        mvc.perform(get("/api/v1/halls/" + hallId + "/seats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(16)))
                .andExpect(jsonPath("$[0].row").value("A"))
                .andExpect(jsonPath("$[0].number").value(1))
                .andExpect(jsonPath("$[15].row").value("C"))
                .andExpect(jsonPath("$[15].number").value(6));
    }

    @Test
    void largeHallIsCreatedInOneRequest() throws Exception {
        UUID venueId = createVenue("Baku");
        StringBuilder rows = new StringBuilder();
        for (int i = 1; i <= 100; i++) {
            rows.append(i > 1 ? "," : "")
                    .append("{\"label\":\"R").append(i).append("\",\"zone\":\"").append(i <= 10 ? "VIP" : "STANDARD")
                    .append("\",\"seats\":100}");
        }
        postJson("/api/v1/venues/" + venueId + "/halls", "{\"name\":\"Stadium\",\"rows\":[" + rows + "]}", 201);
    }

    @Test
    void duplicateRowLabelIsRejected() throws Exception {
        UUID venueId = createVenue("Baku");

        mvc.perform(post("/api/v1/venues/" + venueId + "/halls").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name": "Small", "rows": [
                          {"label": "A", "zone": "STANDARD", "seats": 5},
                          {"label": "a", "zone": "STANDARD", "seats": 5}]}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DUPLICATE_ROW_LABEL"));
    }

    @Test
    void hallNameIsUniquePerVenue() throws Exception {
        UUID venueId = createVenue("Baku");
        String hall = "{\"name\":\"Blue\",\"rows\":[{\"label\":\"A\",\"zone\":\"STANDARD\",\"seats\":3}]}";
        postJson("/api/v1/venues/" + venueId + "/halls", hall, 201);

        mvc.perform(post("/api/v1/venues/" + venueId + "/halls").contentType(MediaType.APPLICATION_JSON).content(hall))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("HALL_ALREADY_EXISTS"));
    }

    @Test
    void hallForUnknownVenueIsNotFound() throws Exception {
        mvc.perform(post("/api/v1/venues/" + UUID.randomUUID() + "/halls").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"rows\":[{\"label\":\"A\",\"zone\":\"VIP\",\"seats\":1}]}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("VENUE_NOT_FOUND"));
    }

    @Test
    void invalidLayoutIsRejected() throws Exception {
        UUID venueId = createVenue("Baku");

        mvc.perform(post("/api/v1/venues/" + venueId + "/halls").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"rows\":[{\"label\":\"A\",\"zone\":\"vip\",\"seats\":0}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors", hasSize(2)));
    }
}
