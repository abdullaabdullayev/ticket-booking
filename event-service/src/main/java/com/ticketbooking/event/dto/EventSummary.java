package com.ticketbooking.event.dto;

import com.ticketbooking.event.model.Event;
import com.ticketbooking.event.model.EventType;

import java.time.Instant;
import java.util.UUID;

/** One row of the public event listing. */
public record EventSummary(UUID id, String title, EventType type, Instant startsAt, Instant salesOpenAt,
                           String venueName, String city) {

    public static EventSummary from(Event event) {
        return new EventSummary(event.getId(), event.getTitle(), event.getType(), event.getStartsAt(),
                event.getSalesOpenAt(), event.getHall().getVenue().getName(), event.getHall().getVenue().getCity());
    }
}
