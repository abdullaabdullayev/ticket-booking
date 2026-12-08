package com.ticketbooking.event.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;

/** A place that hosts events: a concert hall, a cinema, a stadium. */
@Entity
@Table(name = "venues")
public class Venue extends BaseEntity {

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String city;

    private String address;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Venue() {
        // for JPA
    }

    public Venue(String name, String city, String address, Instant createdAt) {
        this.name = Objects.requireNonNull(name).strip();
        this.city = Objects.requireNonNull(city).strip();
        this.address = address == null ? null : address.strip();
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    public String getName() {
        return name;
    }

    public String getCity() {
        return city;
    }

    public String getAddress() {
        return address;
    }
}
