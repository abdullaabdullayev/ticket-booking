package com.ticketbooking.booking.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class EventSeatId implements Serializable {

    @Column(name = "event_id", nullable = false)
    private UUID eventId;

    @Column(name = "seat_id", nullable = false)
    private UUID seatId;

    protected EventSeatId() {
        // for JPA
    }

    public EventSeatId(UUID eventId, UUID seatId) {
        this.eventId = Objects.requireNonNull(eventId);
        this.seatId = Objects.requireNonNull(seatId);
    }

    public UUID getEventId() {
        return eventId;
    }

    public UUID getSeatId() {
        return seatId;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof EventSeatId other && eventId.equals(other.eventId) && seatId.equals(other.seatId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(eventId, seatId);
    }
}
