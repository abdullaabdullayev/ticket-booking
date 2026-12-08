package com.ticketbooking.event.dto;

import com.ticketbooking.event.model.Event;
import com.ticketbooking.event.model.EventStatus;
import com.ticketbooking.event.model.EventType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

public record EventResponse(
        UUID id,
        String title,
        EventType type,
        EventStatus status,
        Instant startsAt,
        Instant endsAt,
        Instant salesOpenAt,
        VenueResponse venue,
        UUID hallId,
        String hallName,
        String currency,
        Map<String, BigDecimal> prices) {

    /** Must be called inside a transaction: reads the lazy hall, venue and prices. */
    public static EventResponse from(Event event) {
        return new EventResponse(event.getId(), event.getTitle(), event.getType(), event.getStatus(),
                event.getStartsAt(), event.getEndsAt(), event.getSalesOpenAt(),
                VenueResponse.from(event.getHall().getVenue()), event.getHall().getId(), event.getHall().getName(),
                event.getCurrency(), new TreeMap<>(event.getPrices()));
    }
}
