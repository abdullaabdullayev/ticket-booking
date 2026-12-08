package com.ticketbooking.booking.dto;

import com.ticketbooking.booking.model.HoldStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record ConfirmResponse(UUID holdId, HoldStatus status, List<TicketView> tickets) {

    public record TicketView(UUID ticketId, UUID seatId, BigDecimal price, String currency) {
    }
}
