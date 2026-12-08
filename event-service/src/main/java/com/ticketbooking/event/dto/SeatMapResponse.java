package com.ticketbooking.event.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Static seat map of an event: every seat with its zone, and the price of each zone.
 * Live availability (held / sold) is not part of the catalog; it comes from the booking side.
 */
public record SeatMapResponse(UUID eventId, UUID hallId, String currency, List<ZonePrice> zones,
                              List<SeatResponse> seats) {

    public record ZonePrice(String zone, BigDecimal price, long seats) {
    }
}
