package com.ticketbooking.booking.config;

import com.ticketbooking.booking.lock.LockStrategy;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.net.URI;
import java.time.Duration;

/** Booking settings bound from {@code booking.*}. */
@ConfigurationProperties(prefix = "booking")
public record BookingProperties(
        @DefaultValue("ATOMIC_UPDATE") LockStrategy lockStrategy,
        @DefaultValue("10m") Duration holdTtl,
        @DefaultValue("10") int maxSeatsPerHold,
        @DefaultValue("3") int lockAttempts,
        @DefaultValue Sweeper sweeper,
        @DefaultValue Catalog catalog) {

    public record Sweeper(@DefaultValue("true") boolean enabled,
                          @DefaultValue("5s") Duration interval,
                          @DefaultValue("200") int batchSize) {
    }

    public record Catalog(@DefaultValue("http://localhost:8081") URI baseUrl) {
    }
}
