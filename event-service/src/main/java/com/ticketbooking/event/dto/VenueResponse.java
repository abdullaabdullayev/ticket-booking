package com.ticketbooking.event.dto;

import com.ticketbooking.event.model.Venue;

import java.util.UUID;

public record VenueResponse(UUID id, String name, String city, String address) {

    public static VenueResponse from(Venue venue) {
        return new VenueResponse(venue.getId(), venue.getName(), venue.getCity(), venue.getAddress());
    }
}
