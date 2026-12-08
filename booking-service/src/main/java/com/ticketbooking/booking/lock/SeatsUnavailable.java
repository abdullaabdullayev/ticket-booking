package com.ticketbooking.booking.lock;

import com.ticketbooking.booking.exception.BookingErrorCode;
import com.ticketbooking.common.error.BusinessException;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

final class SeatsUnavailable {

    private SeatsUnavailable() {
    }

    static BusinessException of(Collection<UUID> seatIds) {
        return new BusinessException(BookingErrorCode.SEATS_UNAVAILABLE,
                seatIds.size() + " of the requested seats are already taken",
                Map.of("unavailableSeats", seatIds.stream().sorted().toList()));
    }
}
