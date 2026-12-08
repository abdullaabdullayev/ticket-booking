package com.ticketbooking.booking.dto;

import java.util.UUID;

public record InventoryResponse(UUID eventId, long seats) {
}
