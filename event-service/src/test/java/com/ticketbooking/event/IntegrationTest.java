package com.ticketbooking.event;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Base for integration tests: one PostgreSQL container for the whole run, shared by all test
 * classes and their cached Spring context. Each test creates its own venue and hall, so tests do
 * not depend on each other's data.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
public abstract class IntegrationTest {

    @ServiceConnection
    protected static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected ObjectMapper json;

    /** A city name no other test uses, so search results contain only this test's events. */
    protected static String uniqueCity() {
        return "City-" + UUID.randomUUID().toString().substring(0, 8);
    }

    protected static Instant daysFromNow(int days) {
        return Instant.now().plus(Duration.ofDays(days)).truncatedTo(ChronoUnit.HOURS);
    }

    protected JsonNode postJson(String url, String body, int expectedStatus) throws Exception {
        String response = mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
        return response.isEmpty() ? null : json.readTree(response);
    }

    protected UUID createVenue(String city) throws Exception {
        JsonNode venue = postJson("/api/v1/venues",
                "{\"name\":\"Arena\",\"city\":\"" + city + "\",\"address\":\"1 Main St\"}", 201);
        return UUID.fromString(venue.get("id").asText());
    }

    /** Hall with rows A (VIP, 4 seats), B and C (STANDARD, 6 seats each): 16 seats. */
    protected UUID createHall(UUID venueId) throws Exception {
        JsonNode hall = postJson("/api/v1/venues/" + venueId + "/halls", """
                {"name": "Hall %s", "rows": [
                  {"label": "A", "zone": "VIP", "seats": 4},
                  {"label": "B", "zone": "STANDARD", "seats": 6},
                  {"label": "C", "zone": "STANDARD", "seats": 6}
                ]}""".formatted(UUID.randomUUID()), 201);
        return UUID.fromString(hall.get("id").asText());
    }

    protected String eventJson(UUID hallId, Instant startsAt, Duration length) {
        return """
                {"hallId": "%s", "title": "Rock Night", "type": "CONCERT",
                 "startsAt": "%s", "endsAt": "%s", "salesOpenAt": "%s",
                 "currency": "AZN", "prices": {"VIP": 120.00, "STANDARD": 40.00}}
                """.formatted(hallId, startsAt, startsAt.plus(length), startsAt.minus(Duration.ofDays(1)));
    }

    protected UUID createEvent(UUID hallId, Instant startsAt) throws Exception {
        JsonNode event = postJson("/api/v1/events", eventJson(hallId, startsAt, Duration.ofHours(3)), 201);
        return UUID.fromString(event.get("id").asText());
    }
}
