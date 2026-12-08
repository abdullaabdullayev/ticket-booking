package com.ticketbooking.booking.dto;

import com.ticketbooking.booking.model.EventSeat;
import com.ticketbooking.booking.model.SeatStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record SeatView(UUID seatId, String row, int number, String zone, BigDecimal price, SeatStatus status) {

    public static SeatView of(EventSeat seat, Instant now) {
        return new SeatView(seat.getSeatId(), seat.getRowLabel(), seat.getNumber(), seat.getZone(), seat.getPrice(),
                seat.visibleStatusAt(now));
    }
}
