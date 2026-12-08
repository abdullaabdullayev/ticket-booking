package com.ticketbooking.booking.model;

import com.ticketbooking.booking.exception.BookingErrorCode;
import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.money.Money;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;
import org.springframework.data.domain.Persistable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** A buyer's temporary claim on a set of seats of one event, turned into tickets on confirmation. */
@Entity
@Table(name = "holds")
public class Hold implements Persistable<UUID> {

    @Id
    private UUID id;

    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private String customerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private HoldStatus status;

    @Column(name = "total_amount", nullable = false, updatable = false)
    private BigDecimal totalAmount;

    @Column(nullable = false, updatable = false, length = 3)
    private String currency;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Version
    private long version;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "hold_seats", joinColumns = @JoinColumn(name = "hold_id"))
    @Column(name = "seat_id", nullable = false)
    private Set<UUID> seatIds = new LinkedHashSet<>();

    @Transient
    private boolean isNew = true;

    protected Hold() {
        // for JPA
    }

    public Hold(UUID id, UUID eventId, String customerId, Set<UUID> seatIds, Money total, Instant expiresAt, Instant now) {
        this.id = Objects.requireNonNull(id);
        this.eventId = Objects.requireNonNull(eventId);
        this.customerId = Objects.requireNonNull(customerId);
        this.seatIds.addAll(seatIds);
        this.totalAmount = total.amount();
        this.currency = total.currency().getCurrencyCode();
        this.status = HoldStatus.ACTIVE;
        this.expiresAt = Objects.requireNonNull(expiresAt);
        this.createdAt = Objects.requireNonNull(now);
    }

    public boolean isExpiredAt(Instant now) {
        return !expiresAt.isAfter(now);
    }

    /** Checks the hold can still be turned into tickets, then marks it confirmed. */
    public void confirm(Instant now) {
        requireActive();
        if (isExpiredAt(now)) {
            throw new BusinessException(BookingErrorCode.HOLD_EXPIRED, "Hold expired at " + expiresAt);
        }
        close(HoldStatus.CONFIRMED, now);
    }

    public void release(Instant now) {
        requireActive();
        close(HoldStatus.RELEASED, now);
    }

    public void expire(Instant now) {
        requireActive();
        close(HoldStatus.EXPIRED, now);
    }

    private void requireActive() {
        if (status != HoldStatus.ACTIVE) {
            throw new BusinessException(BookingErrorCode.HOLD_NOT_ACTIVE, "Hold is " + status);
        }
    }

    private void close(HoldStatus newStatus, Instant now) {
        this.status = newStatus;
        this.closedAt = now;
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        this.isNew = false;
    }

    public UUID getEventId() {
        return eventId;
    }

    public String getCustomerId() {
        return customerId;
    }

    public HoldStatus getStatus() {
        return status;
    }

    public Money getTotal() {
        return new Money(totalAmount, Currency.getInstance(currency));
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Set<UUID> getSeatIds() {
        return Set.copyOf(seatIds);
    }
}
