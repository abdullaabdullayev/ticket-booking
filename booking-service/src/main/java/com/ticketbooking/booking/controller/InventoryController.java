package com.ticketbooking.booking.controller;

import com.ticketbooking.booking.dto.AvailabilityResponse;
import com.ticketbooking.booking.dto.InventoryResponse;
import com.ticketbooking.booking.service.InventoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Inventory")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @PostMapping("/inventory/{eventId}")
    @Operation(summary = "Open an event for sale", description = "Copies seats and prices from the catalog; safe to repeat")
    public InventoryResponse open(@PathVariable UUID eventId) {
        return inventoryService.open(eventId);
    }

    @GetMapping("/events/{eventId}/seats")
    @Operation(summary = "Live seat availability of an event")
    public AvailabilityResponse availability(@PathVariable UUID eventId) {
        return inventoryService.availability(eventId);
    }
}
