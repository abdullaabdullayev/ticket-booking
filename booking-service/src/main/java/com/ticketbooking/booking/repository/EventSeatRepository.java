package com.ticketbooking.booking.repository;

import com.ticketbooking.booking.model.EventSeat;
import com.ticketbooking.booking.model.EventSeatId;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface EventSeatRepository extends JpaRepository<EventSeat, EventSeatId> {

    long countByIdEventId(UUID eventId);

    @Query("select s from EventSeat s where s.id.eventId = :eventId order by s.rowLabel, s.number")
    List<EventSeat> findAllOfEvent(UUID eventId);

    @Query("select s from EventSeat s where s.id.eventId = :eventId and s.id.seatId in :seatIds")
    List<EventSeat> findSeats(UUID eventId, Collection<UUID> seatIds);

    /** Which of the given seats exist in the event. Seats never change after inventory is opened, so no lock is needed. */
    @Query("select s.id.seatId from EventSeat s where s.id.eventId = :eventId and s.id.seatId in :seatIds")
    List<UUID> findExistingSeatIds(UUID eventId, Collection<UUID> seatIds);

    /**
     * Row locks on the requested seats, always taken in seat-id order: two buyers asking for
     * overlapping seats lock them in the same order, so they queue instead of deadlocking.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from EventSeat s where s.id.eventId = :eventId and s.id.seatId in :seatIds order by s.id.seatId")
    List<EventSeat> lockSeats(UUID eventId, Collection<UUID> seatIds);

    /**
     * Holds every requested seat that is free, in one statement. PostgreSQL re-checks the WHERE
     * clause on a row that another transaction changed while this one waited for its lock, so a seat
     * taken in the meantime is simply not updated. The caller compares the row count with the number
     * of seats it asked for.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            update event_seat
               set status = 'HELD', hold_id = :holdId, held_until = :heldUntil, version = version + 1
             where event_id = :eventId
               and seat_id in (:seatIds)
               and (status = 'AVAILABLE' or (status = 'HELD' and held_until <= :now))
            """, nativeQuery = true)
    int holdIfFree(UUID eventId, Collection<UUID> seatIds, UUID holdId, Instant heldUntil, Instant now);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            update event_seat
               set status = 'SOLD', held_until = null, version = version + 1
             where event_id = :eventId and hold_id = :holdId and status = 'HELD'
            """, nativeQuery = true)
    int sellHeldSeats(UUID eventId, UUID holdId);

    /** Frees the seats still held by this hold; seats already re-held by someone else are untouched. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            update event_seat
               set status = 'AVAILABLE', hold_id = null, held_until = null, version = version + 1
             where event_id = :eventId and hold_id = :holdId and status = 'HELD'
            """, nativeQuery = true)
    int releaseHeldSeats(UUID eventId, UUID holdId);
}
