package com.ticketbooking.booking.dto;

import java.util.List;
import java.util.UUID;

/** Live state of every seat of an event. Read from the write model for now; Stage 4 moves it to a Redis projection. */
public record AvailabilityResponse(UUID eventId, long available, long held, long sold, List<SeatView> seats) {
}
