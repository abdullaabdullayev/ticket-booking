package com.ticketbooking.booking.controller;

import com.ticketbooking.booking.dto.ConfirmResponse;
import com.ticketbooking.booking.dto.HoldRequest;
import com.ticketbooking.booking.dto.HoldResponse;
import com.ticketbooking.booking.service.HoldService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.UUID;

/**
 * Seat holds. The buyer is identified by the {@code X-Customer-Id} header, which the gateway sets
 * from the authenticated user (Stage 5); clients never choose it themselves in production.
 */
@RestController
@RequestMapping("/api/v1/holds")
@Tag(name = "Holds")
public class HoldController {

    static final String CUSTOMER_HEADER = "X-Customer-Id";

    private final HoldService holdService;

    public HoldController(HoldService holdService) {
        this.holdService = holdService;
    }

    @PostMapping
    @Operation(summary = "Hold seats", description = "All requested seats or none; the hold expires after the configured TTL")
    public ResponseEntity<HoldResponse> hold(@RequestHeader(CUSTOMER_HEADER) String customerId,
                                             @Valid @RequestBody HoldRequest request) {
        HoldResponse hold = holdService.hold(customerId, request);
        return ResponseEntity.created(URI.create("/api/v1/holds/" + hold.id())).body(hold);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one of the caller's holds")
    public HoldResponse get(@RequestHeader(CUSTOMER_HEADER) String customerId, @PathVariable UUID id) {
        return holdService.get(customerId, id);
    }

    @PostMapping("/{id}/confirm")
    @Operation(summary = "Confirm a hold", description = "Issues one ticket per seat; fails if the hold has expired")
    public ConfirmResponse confirm(@RequestHeader(CUSTOMER_HEADER) String customerId, @PathVariable UUID id) {
        return holdService.confirm(customerId, id);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Release a hold", description = "Gives the seats back immediately")
    public ResponseEntity<Void> release(@RequestHeader(CUSTOMER_HEADER) String customerId, @PathVariable UUID id) {
        holdService.release(customerId, id);
        return ResponseEntity.noContent().build();
    }
}
