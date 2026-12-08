package com.ticketbooking.event.exception;

import com.ticketbooking.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum EventErrorCode implements ErrorCode {

    VENUE_NOT_FOUND(HttpStatus.NOT_FOUND, "Venue not found"),
    HALL_NOT_FOUND(HttpStatus.NOT_FOUND, "Hall not found"),
    HALL_ALREADY_EXISTS(HttpStatus.CONFLICT, "Hall already exists in this venue"),
    DUPLICATE_ROW_LABEL(HttpStatus.BAD_REQUEST, "Row label is used more than once"),
    EVENT_NOT_FOUND(HttpStatus.NOT_FOUND, "Event not found"),
    INVALID_SCHEDULE(HttpStatus.BAD_REQUEST, "Event schedule is invalid"),
    HALL_OCCUPIED(HttpStatus.CONFLICT, "Hall is already booked for this time"),
    PRICE_MISSING(HttpStatus.BAD_REQUEST, "A zone of the hall has no price"),
    UNKNOWN_ZONE(HttpStatus.BAD_REQUEST, "Price given for a zone the hall does not have"),
    UNSUPPORTED_CURRENCY(HttpStatus.BAD_REQUEST, "Currency is not supported"),
    EVENT_NOT_DRAFT(HttpStatus.CONFLICT, "Event is not a draft"),
    EVENT_ALREADY_STARTED(HttpStatus.CONFLICT, "Event has already started"),
    EVENT_ALREADY_CANCELLED(HttpStatus.CONFLICT, "Event is already cancelled");

    private final HttpStatus status;
    private final String title;

    EventErrorCode(HttpStatus status, String title) {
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
