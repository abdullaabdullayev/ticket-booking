package com.ticketbooking.event.repository;

import com.ticketbooking.event.model.Event;
import com.ticketbooking.event.model.EventStatus;
import com.ticketbooking.event.model.EventType;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Builds the public event search from optional filters; a filter that is not given is ignored. */
public final class EventSpecifications {

    private EventSpecifications() {
    }

    public static Specification<Event> publicSearch(String city, EventType type, Instant from, Instant to) {
        List<Specification<Event>> specs = new ArrayList<>();
        specs.add((root, query, cb) -> cb.equal(root.get("status"), EventStatus.PUBLISHED));
        if (city != null && !city.isBlank()) {
            String normalized = city.strip().toLowerCase();
            specs.add((root, query, cb) ->
                    cb.equal(cb.lower(root.join("hall").join("venue").get("city")), normalized));
        }
        if (type != null) {
            specs.add((root, query, cb) -> cb.equal(root.get("type"), type));
        }
        if (from != null) {
            specs.add((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("startsAt"), from));
        }
        if (to != null) {
            specs.add((root, query, cb) -> cb.lessThan(root.get("startsAt"), to));
        }
        return Specification.allOf(specs);
    }
}
