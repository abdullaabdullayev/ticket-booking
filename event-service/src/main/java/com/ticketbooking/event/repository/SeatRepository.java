package com.ticketbooking.event.repository;

import com.ticketbooking.event.model.Seat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface SeatRepository extends JpaRepository<Seat, UUID> {

    List<Seat> findByHallIdOrderByRowIndexAscNumberAsc(UUID hallId);

    @Query("select distinct s.zone from Seat s where s.hallId = :hallId")
    List<String> findZones(UUID hallId);
}
