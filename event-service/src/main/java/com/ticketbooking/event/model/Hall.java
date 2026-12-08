package com.ticketbooking.event.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;

/** A room inside a venue with a fixed seat layout (its {@link Seat}s). */
@Entity
@Table(name = "halls")
public class Hall extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "venue_id", nullable = false, updatable = false)
    private Venue venue;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private int capacity;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Hall() {
        // for JPA
    }

    public Hall(Venue venue, String name, int capacity, Instant createdAt) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be positive");
        }
        this.venue = Objects.requireNonNull(venue);
        this.name = Objects.requireNonNull(name).strip();
        this.capacity = capacity;
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    public Venue getVenue() {
        return venue;
    }

    public String getName() {
        return name;
    }

    public int getCapacity() {
        return capacity;
    }
}
