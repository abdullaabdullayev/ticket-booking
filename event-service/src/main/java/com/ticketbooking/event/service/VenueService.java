package com.ticketbooking.event.service;

import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.event.dto.CreateHallRequest;
import com.ticketbooking.event.dto.CreateVenueRequest;
import com.ticketbooking.event.dto.HallResponse;
import com.ticketbooking.event.dto.SeatResponse;
import com.ticketbooking.event.dto.VenueResponse;
import com.ticketbooking.event.exception.EventErrorCode;
import com.ticketbooking.event.model.Hall;
import com.ticketbooking.event.model.Seat;
import com.ticketbooking.event.model.Venue;
import com.ticketbooking.event.repository.HallRepository;
import com.ticketbooking.event.repository.SeatRepository;
import com.ticketbooking.event.repository.VenueRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class VenueService {

    private final VenueRepository venues;
    private final HallRepository halls;
    private final SeatRepository seats;
    private final Clock clock;

    public VenueService(VenueRepository venues, HallRepository halls, SeatRepository seats, Clock clock) {
        this.venues = venues;
        this.halls = halls;
        this.seats = seats;
        this.clock = clock;
    }

    @Transactional
    public VenueResponse createVenue(CreateVenueRequest request) {
        Venue venue = venues.save(new Venue(request.name(), request.city(), request.address(), clock.instant()));
        return VenueResponse.from(venue);
    }

    @Transactional(readOnly = true)
    public VenueResponse getVenue(UUID id) {
        return VenueResponse.from(findVenue(id));
    }

    /** Creates a hall and generates its seats from the row layout, all in one transaction. */
    @Transactional
    public HallResponse createHall(UUID venueId, CreateHallRequest request) {
        Venue venue = findVenue(venueId);
        String name = request.name().strip();
        if (halls.existsByVenueIdAndNameIgnoreCase(venueId, name)) {
            throw new BusinessException(EventErrorCode.HALL_ALREADY_EXISTS,
                    "Venue already has a hall named '" + name + "'");
        }
        requireUniqueRowLabels(request.rows());

        int capacity = request.rows().stream().mapToInt(CreateHallRequest.Row::seats).sum();
        Hall hall = halls.save(new Hall(venue, name, capacity, clock.instant()));

        List<Seat> layout = new ArrayList<>(capacity);
        for (int rowIndex = 0; rowIndex < request.rows().size(); rowIndex++) {
            CreateHallRequest.Row row = request.rows().get(rowIndex);
            String label = row.label().toUpperCase();
            for (int number = 1; number <= row.seats(); number++) {
                layout.add(new Seat(hall.getId(), row.zone(), rowIndex, label, number));
            }
        }
        seats.saveAll(layout);
        return toResponse(hall, layout);
    }

    @Transactional(readOnly = true)
    public HallResponse getHall(UUID hallId) {
        Hall hall = findHall(hallId);
        return toResponse(hall, seats.findByHallIdOrderByRowIndexAscNumberAsc(hallId));
    }

    @Transactional(readOnly = true)
    public List<SeatResponse> getSeats(UUID hallId) {
        findHall(hallId);
        return seats.findByHallIdOrderByRowIndexAscNumberAsc(hallId).stream().map(SeatResponse::from).toList();
    }

    private static void requireUniqueRowLabels(List<CreateHallRequest.Row> rows) {
        Set<String> seen = new HashSet<>();
        for (CreateHallRequest.Row row : rows) {
            if (!seen.add(row.label().toUpperCase())) {
                throw new BusinessException(EventErrorCode.DUPLICATE_ROW_LABEL,
                        "Row '" + row.label() + "' is defined more than once", Map.of("row", row.label()));
            }
        }
    }

    private static HallResponse toResponse(Hall hall, List<Seat> layout) {
        Map<String, Long> perZone = layout.stream()
                .collect(Collectors.groupingBy(Seat::getZone, TreeMap::new, Collectors.counting()));
        List<HallResponse.ZoneSize> zones = perZone.entrySet().stream()
                .map(e -> new HallResponse.ZoneSize(e.getKey(), e.getValue()))
                .toList();
        return new HallResponse(hall.getId(), hall.getVenue().getId(), hall.getName(), hall.getCapacity(), zones);
    }

    private Venue findVenue(UUID id) {
        return venues.findById(id).orElseThrow(() ->
                new BusinessException(EventErrorCode.VENUE_NOT_FOUND, "Venue " + id + " does not exist"));
    }

    private Hall findHall(UUID id) {
        return halls.findById(id).orElseThrow(() ->
                new BusinessException(EventErrorCode.HALL_NOT_FOUND, "Hall " + id + " does not exist"));
    }
}
