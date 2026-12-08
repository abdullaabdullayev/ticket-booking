package com.ticketbooking.booking.lock;

/**
 * How concurrent holds on the same seats are serialised. All three are correct (no seat is ever
 * held twice); they differ in how losers are treated and in throughput under contention.
 */
public enum LockStrategy {

    /** {@code SELECT ... FOR UPDATE} in seat-id order: later buyers wait, then see the seats taken. */
    PESSIMISTIC,

    /** Read without locks, write with a {@code version} check; a lost race is retried from a fresh read. */
    OPTIMISTIC,

    /** One conditional {@code UPDATE ... WHERE status is free}: the row count says whether every seat was won. */
    ATOMIC_UPDATE
}
