package com.ticketbooking.event.controller;

import com.ticketbooking.event.dto.CreateHallRequest;
import com.ticketbooking.event.dto.CreateVenueRequest;
import com.ticketbooking.event.dto.HallResponse;
import com.ticketbooking.event.dto.SeatResponse;
import com.ticketbooking.event.dto.VenueResponse;
import com.ticketbooking.event.service.VenueService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Venues and halls")
public class VenueController {

    private final VenueService venueService;

    public VenueController(VenueService venueService) {
        this.venueService = venueService;
    }

    @PostMapping("/venues")
    @Operation(summary = "Create a venue")
    public ResponseEntity<VenueResponse> createVenue(@Valid @RequestBody CreateVenueRequest request) {
        VenueResponse venue = venueService.createVenue(request);
        return ResponseEntity.created(URI.create("/api/v1/venues/" + venue.id())).body(venue);
    }

    @GetMapping("/venues/{id}")
    @Operation(summary = "Get a venue")
    public VenueResponse getVenue(@PathVariable UUID id) {
        return venueService.getVenue(id);
    }

    @PostMapping("/venues/{venueId}/halls")
    @Operation(summary = "Create a hall with its seat layout", description = "Seats are generated row by row and numbered from 1")
    public ResponseEntity<HallResponse> createHall(@PathVariable UUID venueId, @Valid @RequestBody CreateHallRequest request) {
        HallResponse hall = venueService.createHall(venueId, request);
        return ResponseEntity.created(URI.create("/api/v1/halls/" + hall.id())).body(hall);
    }

    @GetMapping("/halls/{hallId}")
    @Operation(summary = "Get a hall with seat counts per zone")
    public HallResponse getHall(@PathVariable UUID hallId) {
        return venueService.getHall(hallId);
    }

    @GetMapping("/halls/{hallId}/seats")
    @Operation(summary = "List the seats of a hall in row order")
    public List<SeatResponse> getSeats(@PathVariable UUID hallId) {
        return venueService.getSeats(hallId);
    }
}
