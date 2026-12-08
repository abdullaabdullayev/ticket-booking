package com.ticketbooking.booking.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record HoldRequest(@NotNull UUID eventId, @NotEmpty List<@NotNull UUID> seatIds) {
}
