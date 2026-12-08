package com.ticketbooking.event.repository;

import com.ticketbooking.event.model.Hall;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface HallRepository extends JpaRepository<Hall, UUID> {

    boolean existsByVenueIdAndNameIgnoreCase(UUID venueId, String name);
}
