package com.ticketbooking.booking.model;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One seat of one event: the unit that is held and sold.
 * <p>
 * A hold whose {@code heldUntil} has passed no longer protects the seat, even before the expiry
 * sweeper has cleaned it up: {@link #isFreeAt(Instant)} treats it as available. So a crashed or
 * slow sweeper delays cleanup, never sales.
 */
@Entity
@Table(name = "event_seat")
public class EventSeat {

    @EmbeddedId
    private EventSeatId id;

    @Column(name = "row_label", nullable = false, updatable = false)
    private String rowLabel;

    @Column(name = "seat_number", nullable = false, updatable = false)
    private int number;

    @Column(nullable = false, updatable = false)
    private String zone;

    @Column(nullable = false, updatable = false)
    private BigDecimal price;

    @Column(nullable = false, updatable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SeatStatus status;

    @Column(name = "hold_id")
    private UUID holdId;

    @Column(name = "held_until")
    private Instant heldUntil;

    @Version
    private long version;

    protected EventSeat() {
        // for JPA; rows are created in bulk by InventoryRepository
    }

    public boolean isFreeAt(Instant now) {
        return status == SeatStatus.AVAILABLE || (status == SeatStatus.HELD && !heldUntil.isAfter(now));
    }

    /** Status a buyer sees: an expired hold shows as available. */
    public SeatStatus visibleStatusAt(Instant now) {
        return isFreeAt(now) ? SeatStatus.AVAILABLE : status;
    }

    public void hold(UUID holdId, Instant until, Instant now) {
        if (!isFreeAt(now)) {
            throw new IllegalStateException("Seat " + id.getSeatId() + " is not free");
        }
        this.status = SeatStatus.HELD;
        this.holdId = Objects.requireNonNull(holdId);
        this.heldUntil = Objects.requireNonNull(until);
    }

    public UUID getSeatId() {
        return id.getSeatId();
    }

    public UUID getEventId() {
        return id.getEventId();
    }

    public String getRowLabel() {
        return rowLabel;
    }

    public int getNumber() {
        return number;
    }

    public String getZone() {
        return zone;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public String getCurrency() {
        return currency;
    }

    public SeatStatus getStatus() {
        return status;
    }

    public UUID getHoldId() {
        return holdId;
    }

    public Instant getHeldUntil() {
        return heldUntil;
    }

    public long getVersion() {
        return version;
    }
}
