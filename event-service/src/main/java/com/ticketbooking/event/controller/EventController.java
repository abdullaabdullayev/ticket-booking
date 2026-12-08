package com.ticketbooking.event.controller;

import com.ticketbooking.event.dto.CreateEventRequest;
import com.ticketbooking.event.dto.EventResponse;
import com.ticketbooking.event.dto.EventSummary;
import com.ticketbooking.event.dto.PageResponse;
import com.ticketbooking.event.dto.SeatMapResponse;
import com.ticketbooking.event.model.EventType;
import com.ticketbooking.event.service.EventService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/events")
@Tag(name = "Events")
public class EventController {

    private final EventService eventService;

    public EventController(EventService eventService) {
        this.eventService = eventService;
    }

    @PostMapping
    @Operation(summary = "Create a draft event", description = "Every zone of the hall needs a price; the hall must be free at that time")
    public ResponseEntity<EventResponse> create(@Valid @RequestBody CreateEventRequest request) {
        EventResponse event = eventService.create(request);
        return ResponseEntity.created(URI.create("/api/v1/events/" + event.id())).body(event);
    }

    @GetMapping
    @Operation(summary = "Search published events", description = "All filters are optional; results are ordered by start time")
    public PageResponse<EventSummary> search(@RequestParam(required = false) String city,
                                             @RequestParam(required = false) EventType type,
                                             @RequestParam(required = false) Instant from,
                                             @RequestParam(required = false) Instant to,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size) {
        return eventService.search(city, type, from, to, page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get an event")
    public EventResponse get(@PathVariable UUID id) {
        return eventService.get(id);
    }

    @GetMapping("/{id}/seat-map")
    @Operation(summary = "Seats and zone prices of an event", description = "Static layout; live availability comes from the booking side")
    public SeatMapResponse seatMap(@PathVariable UUID id) {
        return eventService.seatMap(id);
    }

    @PostMapping("/{id}/publish")
    @Operation(summary = "Publish a draft event")
    public EventResponse publish(@PathVariable UUID id) {
        return eventService.publish(id);
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel an event", description = "Frees the hall's time slot")
    public EventResponse cancel(@PathVariable UUID id) {
        return eventService.cancel(id);
    }
}
