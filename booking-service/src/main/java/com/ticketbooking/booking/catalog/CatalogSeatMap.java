package com.ticketbooking.booking.catalog;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** The part of event-service's seat map that the booking side needs to build an event's inventory. */
public record CatalogSeatMap(UUID eventId, String currency, List<ZonePrice> zones, List<Seat> seats) {

    public record ZonePrice(String zone, BigDecimal price) {
    }

    public record Seat(UUID id, String row, int number, String zone) {
    }
}
