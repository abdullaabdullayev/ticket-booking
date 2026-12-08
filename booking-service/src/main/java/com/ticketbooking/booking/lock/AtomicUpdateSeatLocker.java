package com.ticketbooking.booking.lock;

import com.ticketbooking.booking.model.EventSeat;
import com.ticketbooking.booking.repository.EventSeatRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * One conditional {@code UPDATE ... WHERE status is free} for all requested seats.
 * <p>
 * No read-modify-write cycle in the application: the database checks and changes each row
 * atomically. If fewer rows changed than seats were asked for, someone else got a seat first and
 * the transaction is rolled back, releasing the seats this request did manage to update.
 */
@Component
public class AtomicUpdateSeatLocker implements SeatLocker {

    private final EventSeatRepository seats;

    public AtomicUpdateSeatLocker(EventSeatRepository seats) {
        this.seats = seats;
    }

    @Override
    public LockStrategy strategy() {
        return LockStrategy.ATOMIC_UPDATE;
    }

    @Override
    public List<EventSeat> holdAll(UUID eventId, Set<UUID> seatIds, UUID holdId, Instant heldUntil, Instant now) {
        int updated = seats.holdIfFree(eventId, seatIds, holdId, heldUntil, now);
        List<EventSeat> result = seats.findSeats(eventId, seatIds);
        if (updated != seatIds.size()) {
            throw SeatsUnavailable.of(result.stream()
                    .filter(s -> !holdId.equals(s.getHoldId()))
                    .map(EventSeat::getSeatId)
                    .toList());
        }
        return result;
    }
}
