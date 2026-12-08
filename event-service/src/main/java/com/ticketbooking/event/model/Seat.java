package com.ticketbooking.event.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.Objects;
import java.util.UUID;

/**
 * A physical seat in a hall, e.g. row "C", seat 14, zone "VIP".
 * <p>
 * The zone decides the price: each event sets one price per zone of its hall.
 * {@code rowIndex} keeps rows in the order they were defined, so "AA" can follow "Z".
 */
@Entity
@Table(name = "seats")
public class Seat extends BaseEntity {

    @Column(name = "hall_id", nullable = false, updatable = false)
    private UUID hallId;

    @Column(nullable = false)
    private String zone;

    @Column(name = "row_index", nullable = false)
    private int rowIndex;

    @Column(name = "row_label", nullable = false)
    private String rowLabel;

    @Column(name = "seat_number", nullable = false)
    private int number;

    protected Seat() {
        // for JPA
    }

    public Seat(UUID hallId, String zone, int rowIndex, String rowLabel, int number) {
        this.hallId = Objects.requireNonNull(hallId);
        this.zone = Objects.requireNonNull(zone);
        this.rowIndex = rowIndex;
        this.rowLabel = Objects.requireNonNull(rowLabel);
        this.number = number;
    }

    public UUID getHallId() {
        return hallId;
    }

    public String getZone() {
        return zone;
    }

    public int getRowIndex() {
        return rowIndex;
    }

    public String getRowLabel() {
        return rowLabel;
    }

    public int getNumber() {
        return number;
    }
}
