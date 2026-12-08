package com.ticketbooking.booking.lock;

import com.ticketbooking.booking.model.EventSeat;
import com.ticketbooking.booking.repository.EventSeatRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Reads the seats without locking and writes them back with {@code WHERE version = ?}.
 * <p>
 * If another buyer changed a seat in between, the update matches no row and Hibernate raises an
 * optimistic-lock failure; the caller retries from a fresh read, which then shows the seat as taken.
 * Cheap when buyers want different seats, wasteful when they all want the same ones.
 */
@Component
public class OptimisticSeatLocker implements SeatLocker {

    private final EventSeatRepository seats;

    public OptimisticSeatLocker(EventSeatRepository seats) {
        this.seats = seats;
    }

    @Override
    public LockStrategy strategy() {
        return LockStrategy.OPTIMISTIC;
    }

    @Override
    public List<EventSeat> holdAll(UUID eventId, Set<UUID> seatIds, UUID holdId, Instant heldUntil, Instant now) {
        List<EventSeat> current = seats.findSeats(eventId, seatIds);
        List<UUID> taken = current.stream().filter(s -> !s.isFreeAt(now)).map(EventSeat::getSeatId).toList();
        if (!taken.isEmpty()) {
            throw SeatsUnavailable.of(taken);
        }
        current.forEach(seat -> seat.hold(holdId, heldUntil, now));
        seats.flush(); // version check happens here, inside the retryable unit of work
        return current;
    }
}
