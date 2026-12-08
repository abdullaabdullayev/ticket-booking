package com.ticketbooking.event.dto;

import com.ticketbooking.event.model.Seat;

import java.util.UUID;

public record SeatResponse(UUID id, String row, int number, String zone) {

    public static SeatResponse from(Seat seat) {
        return new SeatResponse(seat.getId(), seat.getRowLabel(), seat.getNumber(), seat.getZone());
    }
}
