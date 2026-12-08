package com.ticketbooking.booking.dto;

import com.ticketbooking.booking.model.EventSeat;
import com.ticketbooking.booking.model.Hold;
import com.ticketbooking.booking.model.HoldStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public record HoldResponse(UUID id, UUID eventId, HoldStatus status, Instant expiresAt, BigDecimal total,
                           String currency, List<SeatView> seats) {

    public static HoldResponse of(Hold hold, List<EventSeat> seats, Instant now) {
        List<SeatView> views = seats.stream()
                .sorted(Comparator.comparing(EventSeat::getRowLabel).thenComparingInt(EventSeat::getNumber))
                .map(s -> SeatView.of(s, now))
                .toList();
        return new HoldResponse(hold.getId(), hold.getEventId(), hold.getStatus(), hold.getExpiresAt(),
                hold.getTotal().amount(), hold.getTotal().currency().getCurrencyCode(), views);
    }
}
