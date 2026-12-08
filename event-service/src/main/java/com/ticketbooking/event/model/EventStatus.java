package com.ticketbooking.event.model;

/**
 * DRAFT: being set up, invisible to buyers.
 * PUBLISHED: listed and sellable once {@code salesOpenAt} has passed.
 * CANCELLED: final; frees the hall's time slot.
 */
public enum EventStatus {
    DRAFT, PUBLISHED, CANCELLED
}
