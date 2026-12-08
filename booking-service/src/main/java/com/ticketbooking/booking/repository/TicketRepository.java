package com.ticketbooking.booking.repository;

import com.ticketbooking.booking.model.Ticket;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface TicketRepository extends JpaRepository<Ticket, UUID> {

    long countByEventId(UUID eventId);
}
