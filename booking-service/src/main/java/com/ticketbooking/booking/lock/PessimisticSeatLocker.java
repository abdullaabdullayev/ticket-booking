package com.ticketbooking.booking.lock;

import com.ticketbooking.booking.model.EventSeat;
import com.ticketbooking.booking.repository.EventSeatRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * {@code SELECT ... FOR UPDATE} on the requested seats, in seat-id order.
 * <p>
 * A second buyer for the same seats blocks on the row lock until the first commits, then reads
 * the new state and gets {@code SEATS_UNAVAILABLE}. Nobody does wasted work, but buyers of a hot
 * block are served one at a time and hold a connection while they wait ({@code lock_timeout} caps it).
 */
@Component
public class PessimisticSeatLocker implements SeatLocker {

    private final EventSeatRepository seats;

    public PessimisticSeatLocker(EventSeatRepository seats) {
        this.seats = seats;
    }

    @Override
    public LockStrategy strategy() {
        return LockStrategy.PESSIMISTIC;
    }

    @Override
    public List<EventSeat> holdAll(UUID eventId, Set<UUID> seatIds, UUID holdId, Instant heldUntil, Instant now) {
        List<EventSeat> locked = seats.lockSeats(eventId, seatIds);
        List<UUID> taken = locked.stream().filter(s -> !s.isFreeAt(now)).map(EventSeat::getSeatId).toList();
        if (!taken.isEmpty()) {
            throw SeatsUnavailable.of(taken);
        }
        locked.forEach(seat -> seat.hold(holdId, heldUntil, now));
        return locked;
    }
}
