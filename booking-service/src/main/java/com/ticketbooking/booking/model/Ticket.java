package com.ticketbooking.booking.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Proof of purchase for one seat. {@code UNIQUE (event_id, seat_id)} makes a second ticket for a seat impossible. */
@Entity
@Table(name = "tickets")
public class Ticket implements Persistable<UUID> {

    @Id
    private UUID id;

    @Column(name = "hold_id", nullable = false, updatable = false)
    private UUID holdId;

    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "seat_id", nullable = false, updatable = false)
    private UUID seatId;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private String customerId;

    @Column(nullable = false, updatable = false)
    private BigDecimal price;

    @Column(nullable = false, updatable = false, length = 3)
    private String currency;

    @Column(name = "issued_at", nullable = false, updatable = false)
    private Instant issuedAt;

    @Transient
    private boolean isNew = true;

    protected Ticket() {
        // for JPA
    }

    public Ticket(Hold hold, EventSeat seat, Instant now) {
        this.id = UUID.randomUUID();
        this.holdId = hold.getId();
        this.eventId = seat.getEventId();
        this.seatId = seat.getSeatId();
        this.customerId = hold.getCustomerId();
        this.price = seat.getPrice();
        this.currency = seat.getCurrency();
        this.issuedAt = now;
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

    public UUID getSeatId() {
        return seatId;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public String getCurrency() {
        return currency;
    }
}
