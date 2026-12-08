package com.ticketbooking.booking.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ticketbooking.booking.IntegrationTest;
import com.ticketbooking.booking.exception.BookingErrorCode;
import com.ticketbooking.booking.model.SeatStatus;
import com.ticketbooking.booking.repository.EventSeatRepository;
import com.ticketbooking.booking.service.HoldExpirySweeper;
import com.ticketbooking.common.error.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class HoldApiIntegrationTest extends IntegrationTest {

    private static final String ALICE = "alice";
    private static final String BOB = "bob";

    @Autowired
    private ObjectMapper json;

    @Autowired
    private HoldExpirySweeper sweeper;

    @Autowired
    private EventSeatRepository seatRepository;

    private ResultActions hold(String customer, UUID eventId, UUID... seats) throws Exception {
        String seatJson = List.of(seats).stream().map(s -> "\"" + s + "\"").collect(Collectors.joining(","));
        return mvc.perform(post("/api/v1/holds").header("X-Customer-Id", customer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"eventId\":\"" + eventId + "\",\"seatIds\":[" + seatJson + "]}"));
    }

    private UUID holdId(ResultActions result) throws Exception {
        JsonNode body = json.readTree(result.andReturn().getResponse().getContentAsString());
        return UUID.fromString(body.get("id").asText());
    }

    @Test
    void holdsSeatsAndPricesThem() throws Exception {
        OpenedEvent event = openEvent(2, 5);

        hold(ALICE, event.id(), event.seat(0), event.seat(5)) // one VIP, one STANDARD
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.total").value(140.00))
                .andExpect(jsonPath("$.currency").value("AZN"))
                .andExpect(jsonPath("$.seats", hasSize(2)))
                .andExpect(jsonPath("$.seats[0].status").value("HELD"))
                .andExpect(jsonPath("$.expiresAt").value(clock.instant().plus(Duration.ofMinutes(10)).toString()));

        mvc.perform(get("/api/v1/events/" + event.id() + "/seats"))
                .andExpect(jsonPath("$.available").value(8))
                .andExpect(jsonPath("$.held").value(2))
                .andExpect(jsonPath("$.sold").value(0));
    }

    @Test
    void heldSeatCannotBeHeldAgainAndNothingIsHeldPartially() throws Exception {
        OpenedEvent event = openEvent(1, 5);
        hold(ALICE, event.id(), event.seat(1)).andExpect(status().isCreated());

        hold(BOB, event.id(), event.seat(0), event.seat(1), event.seat(2))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SEATS_UNAVAILABLE"))
                .andExpect(jsonPath("$.unavailableSeats", hasSize(1)))
                .andExpect(jsonPath("$.unavailableSeats[0]").value(event.seat(1).toString()));

        // all-or-nothing: seats 0 and 2 were not left held by Bob's failed request
        mvc.perform(get("/api/v1/events/" + event.id() + "/seats"))
                .andExpect(jsonPath("$.held").value(1))
                .andExpect(jsonPath("$.available").value(4));
    }

    @Test
    void confirmIssuesOneTicketPerSeatOnlyOnce() throws Exception {
        OpenedEvent event = openEvent(1, 4);
        UUID holdId = holdId(hold(ALICE, event.id(), event.seat(0), event.seat(1)).andExpect(status().isCreated()));

        mvc.perform(post("/api/v1/holds/" + holdId + "/confirm").header("X-Customer-Id", ALICE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.tickets", hasSize(2)));

        mvc.perform(post("/api/v1/holds/" + holdId + "/confirm").header("X-Customer-Id", ALICE))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("HOLD_NOT_ACTIVE"));

        mvc.perform(get("/api/v1/events/" + event.id() + "/seats"))
                .andExpect(jsonPath("$.sold").value(2));

        hold(BOB, event.id(), event.seat(0)).andExpect(status().isConflict());
    }

    @Test
    void releaseGivesSeatsBack() throws Exception {
        OpenedEvent event = openEvent(1, 3);
        UUID holdId = holdId(hold(ALICE, event.id(), event.seat(0)));

        mvc.perform(delete("/api/v1/holds/" + holdId).header("X-Customer-Id", ALICE))
                .andExpect(status().isNoContent());

        hold(BOB, event.id(), event.seat(0)).andExpect(status().isCreated());
        mvc.perform(get("/api/v1/holds/" + holdId).header("X-Customer-Id", ALICE))
                .andExpect(jsonPath("$.status").value("RELEASED"));
    }

    @Test
    void anotherCustomersHoldLooksMissing() throws Exception {
        OpenedEvent event = openEvent(1, 3);
        UUID holdId = holdId(hold(ALICE, event.id(), event.seat(0)));

        mvc.perform(get("/api/v1/holds/" + holdId).header("X-Customer-Id", BOB))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("HOLD_NOT_FOUND"));
        mvc.perform(post("/api/v1/holds/" + holdId + "/confirm").header("X-Customer-Id", BOB))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/holds/" + holdId).header("X-Customer-Id", BOB))
                .andExpect(status().isNotFound());
    }

    @Test
    void expiredHoldCannotBeConfirmedAndItsSeatsAreSellableBeforeTheSweeperRuns() throws Exception {
        OpenedEvent event = openEvent(1, 3);
        UUID aliceHold = holdId(hold(ALICE, event.id(), event.seat(0)));

        clock.advance(Duration.ofMinutes(10));

        mvc.perform(post("/api/v1/holds/" + aliceHold + "/confirm").header("X-Customer-Id", ALICE))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("HOLD_EXPIRED"));
        mvc.perform(get("/api/v1/events/" + event.id() + "/seats"))
                .andExpect(jsonPath("$.seats[0].status").value("AVAILABLE"));

        UUID bobHold = holdId(hold(BOB, event.id(), event.seat(0)).andExpect(status().isCreated()));
        mvc.perform(post("/api/v1/holds/" + bobHold + "/confirm").header("X-Customer-Id", BOB))
                .andExpect(status().isOk());

        // the sweeper later closes Alice's hold without touching the seat Bob now owns
        sweeper.sweep();
        mvc.perform(get("/api/v1/holds/" + aliceHold).header("X-Customer-Id", ALICE))
                .andExpect(jsonPath("$.status").value("EXPIRED"));
        assertThat(seatRepository.findSeats(event.id(), List.of(event.seat(0))).getFirst().getStatus())
                .isEqualTo(SeatStatus.SOLD);
    }

    @Test
    void sweeperFreesSeatsOfExpiredHolds() throws Exception {
        OpenedEvent event = openEvent(1, 3);
        UUID holdId = holdId(hold(ALICE, event.id(), event.seat(0), event.seat(1)));
        sweeper.sweep(); // not expired yet: nothing to do for this hold

        mvc.perform(get("/api/v1/holds/" + holdId).header("X-Customer-Id", ALICE))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        clock.advance(Duration.ofMinutes(11));
        sweeper.sweep();

        mvc.perform(get("/api/v1/holds/" + holdId).header("X-Customer-Id", ALICE))
                .andExpect(jsonPath("$.status").value("EXPIRED"));
        assertThat(seatRepository.findSeats(event.id(), List.of(event.seat(0), event.seat(1))))
                .allSatisfy(seat -> {
                    assertThat(seat.getStatus()).isEqualTo(SeatStatus.AVAILABLE);
                    assertThat(seat.getHoldId()).isNull();
                });
    }

    @Test
    void requestValidation() throws Exception {
        OpenedEvent event = openEvent(2, 10);

        hold(ALICE, event.id(), event.seats().subList(0, 11).toArray(UUID[]::new))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TOO_MANY_SEATS"));

        UUID stranger = UUID.randomUUID();
        hold(ALICE, event.id(), event.seat(0), stranger)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("UNKNOWN_SEAT"))
                .andExpect(jsonPath("$.unknownSeats", hasItem(stranger.toString())));

        hold(ALICE, UUID.randomUUID(), event.seat(0))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("INVENTORY_NOT_OPEN"));

        mvc.perform(post("/api/v1/holds").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventId\":\"" + event.id() + "\",\"seatIds\":[\"" + event.seat(0) + "\"]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void openingInventoryIsIdempotent() throws Exception {
        OpenedEvent event = openEvent(3, 4);

        mvc.perform(post("/api/v1/inventory/" + event.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.seats").value(12));
    }

    @Test
    void eventUnknownToCatalogCannotBeOpened() throws Exception {
        UUID eventId = UUID.randomUUID();
        when(catalog.seatMap(eventId)).thenThrow(new BusinessException(BookingErrorCode.EVENT_NOT_FOUND, "missing"));

        mvc.perform(post("/api/v1/inventory/" + eventId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("EVENT_NOT_FOUND"));
    }
}
