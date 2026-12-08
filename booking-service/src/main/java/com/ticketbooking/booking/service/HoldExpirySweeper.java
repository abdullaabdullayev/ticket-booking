package com.ticketbooking.booking.service;

import com.ticketbooking.booking.config.BookingProperties;
import com.ticketbooking.booking.model.Hold;
import com.ticketbooking.booking.repository.EventSeatRepository;
import com.ticketbooking.booking.repository.HoldRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Marks holds whose TTL ran out as EXPIRED and frees their seats.
 * <p>
 * Expired seats are already sellable before this runs (see {@code EventSeat#isFreeAt}); the sweeper
 * keeps the data tidy and the hold history accurate. Redis key-expiry events are deliberately not
 * used as the trigger: they are best-effort and can be lost.
 */
@Component
public class HoldExpirySweeper {

    private static final Logger log = LoggerFactory.getLogger(HoldExpirySweeper.class);

    private final HoldRepository holds;
    private final EventSeatRepository seats;
    private final TransactionTemplate tx;
    private final BookingProperties properties;
    private final Clock clock;

    public HoldExpirySweeper(HoldRepository holds, EventSeatRepository seats, PlatformTransactionManager transactionManager,
                             BookingProperties properties, Clock clock) {
        this.holds = holds;
        this.seats = seats;
        this.tx = new TransactionTemplate(transactionManager);
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${booking.sweeper.interval:5s}")
    public void sweep() {
        int total = 0;
        int swept;
        do {
            swept = sweepBatch();
            total += swept;
        } while (swept == properties.sweeper().batchSize());
        if (total > 0) {
            log.info("Expired {} holds", total);
        }
    }

    /** One transaction, at most {@code batch-size} holds. Returns how many were expired. */
    public int sweepBatch() {
        Integer swept = tx.execute(status -> {
            Instant now = clock.instant();
            List<UUID> expired = holds.lockExpired(now, properties.sweeper().batchSize());
            for (UUID id : expired) {
                Hold hold = holds.findById(id).orElseThrow();
                hold.expire(now);
                seats.releaseHeldSeats(hold.getEventId(), id);
            }
            return expired.size();
        });
        return swept == null ? 0 : swept;
    }
}
