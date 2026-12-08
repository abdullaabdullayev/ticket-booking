package com.ticketbooking.booking.exception;

import com.ticketbooking.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum BookingErrorCode implements ErrorCode {

    EVENT_NOT_FOUND(HttpStatus.NOT_FOUND, "Event not found"),
    INVENTORY_NOT_OPEN(HttpStatus.NOT_FOUND, "Event is not on sale"),
    UNKNOWN_SEAT(HttpStatus.BAD_REQUEST, "Seat does not belong to the event"),
    TOO_MANY_SEATS(HttpStatus.BAD_REQUEST, "Too many seats in one hold"),
    SEATS_UNAVAILABLE(HttpStatus.CONFLICT, "Seats are not available"),
    HOLD_NOT_FOUND(HttpStatus.NOT_FOUND, "Hold not found"),
    HOLD_NOT_ACTIVE(HttpStatus.CONFLICT, "Hold is no longer active"),
    HOLD_EXPIRED(HttpStatus.CONFLICT, "Hold has expired");

    private final HttpStatus status;
    private final String title;

    BookingErrorCode(HttpStatus status, String title) {
        this.status = status;
        this.title = title;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String title() {
        return title;
    }
}
