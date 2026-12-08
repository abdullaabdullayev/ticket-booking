package com.ticketbooking.booking.repository;

import com.ticketbooking.booking.model.Hold;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HoldRepository extends JpaRepository<Hold, UUID> {

    /** Confirm, release and the sweeper all lock the hold row first, so they never act on it at the same time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from Hold h where h.id = :id")
    Optional<Hold> lockById(UUID id);

    /**
     * Expired active holds, locked with SKIP LOCKED: several service instances can sweep in parallel,
     * each taking different rows, and a hold being confirmed right now is skipped rather than waited for.
     */
    @Query(value = """
            select id from holds
             where status = 'ACTIVE' and expires_at <= :now
             order by expires_at
             limit :limit
             for update skip locked
            """, nativeQuery = true)
    List<UUID> lockExpired(Instant now, int limit);
}
