package com.ticketbooking.booking.lock;

import com.ticketbooking.booking.model.EventSeat;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Puts a hold on a set of seats: all of them or none.
 * <p>
 * Runs inside the caller's transaction. When a seat is not free it throws {@code SEATS_UNAVAILABLE}
 * and the transaction rolls back, so no seat of the request stays held. A lost lock race surfaces
 * as a Spring {@link org.springframework.dao.ConcurrencyFailureException}, which the caller may retry.
 */
public interface SeatLocker {

    LockStrategy strategy();

    /** @param seatIds seats known to exist in the event */
    List<EventSeat> holdAll(UUID eventId, Set<UUID> seatIds, UUID holdId, Instant heldUntil, Instant now);
}
