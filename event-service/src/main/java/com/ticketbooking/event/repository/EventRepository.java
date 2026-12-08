package com.ticketbooking.event.repository;

import com.ticketbooking.event.model.Event;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.UUID;

public interface EventRepository extends JpaRepository<Event, UUID>, JpaSpecificationExecutor<Event> {

    /** Listing pages show the venue of every event; fetch it in the same query instead of one per row. */
    @Override
    @EntityGraph(attributePaths = {"hall", "hall.venue"})
    Page<Event> findAll(Specification<Event> spec, Pageable pageable);

    /** Fast, friendly pre-check. The {@code events_no_overlap} constraint is what actually guarantees it. */
    @Query("""
            select count(e) > 0 from Event e
             where e.hall.id = :hallId
               and e.status <> com.ticketbooking.event.model.EventStatus.CANCELLED
               and e.startsAt < :endsAt and e.endsAt > :startsAt
            """)
    boolean existsOverlapping(UUID hallId, Instant startsAt, Instant endsAt);
}
