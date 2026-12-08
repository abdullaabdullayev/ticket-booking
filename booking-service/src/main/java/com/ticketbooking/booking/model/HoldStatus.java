package com.ticketbooking.booking.model;

/**
 * ACTIVE: seats are reserved for the buyer until {@code expiresAt}.
 * CONFIRMED: tickets issued. RELEASED: the buyer gave the seats back. EXPIRED: the TTL ran out.
 */
public enum HoldStatus {
    ACTIVE, CONFIRMED, RELEASED, EXPIRED
}
