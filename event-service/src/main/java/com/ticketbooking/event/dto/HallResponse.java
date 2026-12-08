package com.ticketbooking.event.dto;

import java.util.List;
import java.util.UUID;

public record HallResponse(UUID id, UUID venueId, String name, int capacity, List<ZoneSize> zones) {

    public record ZoneSize(String zone, long seats) {
    }
}
