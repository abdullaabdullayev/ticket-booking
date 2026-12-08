package com.ticketbooking.booking.service;

import com.ticketbooking.booking.config.BookingProperties;
import com.ticketbooking.booking.dto.ConfirmResponse;
import com.ticketbooking.booking.dto.HoldRequest;
import com.ticketbooking.booking.dto.HoldResponse;
import com.ticketbooking.booking.exception.BookingErrorCode;
import com.ticketbooking.booking.lock.LockStrategy;
import com.ticketbooking.booking.lock.SeatLocker;
import com.ticketbooking.booking.model.EventSeat;
import com.ticketbooking.booking.model.Hold;
import com.ticketbooking.booking.model.Ticket;
import com.ticketbooking.booking.repository.EventSeatRepository;
import com.ticketbooking.booking.repository.HoldRepository;
import com.ticketbooking.booking.repository.TicketRepository;
import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.money.Money;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.Currency;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class HoldService {

    private static final Logger log = LoggerFactory.getLogger(HoldService.class);

    private final EventSeatRepository seats;
    private final HoldRepository holds;
    private final TicketRepository tickets;
    private final Map<LockStrategy, SeatLocker> lockers = new EnumMap<>(LockStrategy.class);
    private final TransactionTemplate tx;
    private final BookingProperties properties;
    private final Clock clock;

    public HoldService(EventSeatRepository seats, HoldRepository holds, TicketRepository tickets, List<SeatLocker> lockers,
                       PlatformTransactionManager transactionManager, BookingProperties properties, Clock clock) {
        this.seats = seats;
        this.holds = holds;
        this.tickets = tickets;
        lockers.forEach(locker -> this.lockers.put(locker.strategy(), locker));
        this.tx = new TransactionTemplate(transactionManager);
        this.properties = properties;
        this.clock = clock;
    }

    public HoldResponse hold(String customerId, HoldRequest request) {
        return hold(customerId, request, properties.lockStrategy());
    }

    /**
     * Holds all requested seats or none. Each attempt is its own transaction; an attempt that lost a
     * lock race (version conflict, lock timeout, deadlock victim) is retried from scratch, and the
     * retry normally ends in a clear {@code SEATS_UNAVAILABLE} because the winner has committed.
     */
    public HoldResponse hold(String customerId, HoldRequest request, LockStrategy strategy) {
        Set<UUID> seatIds = new LinkedHashSet<>(request.seatIds());
        if (seatIds.size() > properties.maxSeatsPerHold()) {
            throw new BusinessException(BookingErrorCode.TOO_MANY_SEATS,
                    "At most " + properties.maxSeatsPerHold() + " seats can be held at once");
        }
        requireSeatsExist(request.eventId(), seatIds);
        SeatLocker locker = lockers.get(strategy);

        for (int attempt = 1; ; attempt++) {
            try {
                return tx.execute(status -> holdOnce(customerId, request.eventId(), seatIds, locker));
            } catch (ConcurrencyFailureException e) {
                if (attempt >= properties.lockAttempts()) {
                    throw e;
                }
                log.debug("Hold attempt {} with {} lost a lock race, retrying: {}", attempt, strategy, e.getMessage());
                backOff(attempt);
            }
        }
    }

    private HoldResponse holdOnce(String customerId, UUID eventId, Set<UUID> seatIds, SeatLocker locker) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(properties.holdTtl());
        UUID holdId = UUID.randomUUID();

        List<EventSeat> held = locker.holdAll(eventId, seatIds, holdId, expiresAt, now);

        Currency currency = Currency.getInstance(held.getFirst().getCurrency());
        Money total = held.stream()
                .map(s -> new Money(s.getPrice(), currency))
                .reduce(Money.zero(currency), Money::add);
        Hold hold = holds.save(new Hold(holdId, eventId, customerId, seatIds, total, expiresAt, now));
        return HoldResponse.of(hold, held, now);
    }

    @Transactional(readOnly = true)
    public HoldResponse get(String customerId, UUID holdId) {
        Hold hold = holds.findById(holdId).filter(h -> h.getCustomerId().equals(customerId))
                .orElseThrow(() -> holdNotFound(holdId));
        return HoldResponse.of(hold, seats.findSeats(hold.getEventId(), hold.getSeatIds()), clock.instant());
    }

    /** Turns an active, unexpired hold into tickets. Payment is added in Stage 6. */
    @Transactional
    public ConfirmResponse confirm(String customerId, UUID holdId) {
        Hold hold = lockOwnHold(customerId, holdId);
        Instant now = clock.instant();
        hold.confirm(now);

        int sold = seats.sellHeldSeats(hold.getEventId(), holdId);
        if (sold != hold.getSeatIds().size()) {
            // cannot happen while the hold is unexpired; refuse rather than sell a partial order
            throw new BusinessException(BookingErrorCode.HOLD_EXPIRED, "Some seats of the hold are no longer reserved");
        }
        List<Ticket> issued = seats.findSeats(hold.getEventId(), hold.getSeatIds()).stream()
                .map(seat -> new Ticket(hold, seat, now))
                .toList();
        tickets.saveAll(issued);
        return new ConfirmResponse(holdId, hold.getStatus(), issued.stream()
                .map(t -> new ConfirmResponse.TicketView(t.getId(), t.getSeatId(), t.getPrice(), t.getCurrency()))
                .toList());
    }

    /** The buyer gives the seats back before the TTL runs out. */
    @Transactional
    public void release(String customerId, UUID holdId) {
        Hold hold = lockOwnHold(customerId, holdId);
        hold.release(clock.instant());
        seats.releaseHeldSeats(hold.getEventId(), holdId);
    }

    private Hold lockOwnHold(String customerId, UUID holdId) {
        // another customer's hold is reported as missing, so hold ids cannot be probed
        return holds.lockById(holdId).filter(h -> h.getCustomerId().equals(customerId))
                .orElseThrow(() -> holdNotFound(holdId));
    }

    private void requireSeatsExist(UUID eventId, Set<UUID> seatIds) {
        List<UUID> existing = seats.findExistingSeatIds(eventId, seatIds);
        if (existing.size() == seatIds.size()) {
            return;
        }
        if (existing.isEmpty() && seats.countByIdEventId(eventId) == 0) {
            throw new BusinessException(BookingErrorCode.INVENTORY_NOT_OPEN, "Event " + eventId + " is not on sale");
        }
        Set<UUID> unknown = new LinkedHashSet<>(seatIds);
        existing.forEach(unknown::remove);
        throw new BusinessException(BookingErrorCode.UNKNOWN_SEAT, "Seats do not belong to event " + eventId,
                Map.of("unknownSeats", List.copyOf(unknown)));
    }

    private static BusinessException holdNotFound(UUID holdId) {
        return new BusinessException(BookingErrorCode.HOLD_NOT_FOUND, "Hold " + holdId + " does not exist");
    }

    /** Short randomised pause so that retrying losers do not collide again in lock-step. */
    private static void backOff(int attempt) {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextLong(5, 20L * attempt + 1));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while retrying a hold", e);
        }
    }
}
