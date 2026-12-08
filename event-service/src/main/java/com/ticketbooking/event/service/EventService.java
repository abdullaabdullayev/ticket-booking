package com.ticketbooking.event.service;

import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.event.config.CatalogProperties;
import com.ticketbooking.event.dto.CreateEventRequest;
import com.ticketbooking.event.dto.EventResponse;
import com.ticketbooking.event.dto.EventSummary;
import com.ticketbooking.event.dto.PageResponse;
import com.ticketbooking.event.dto.SeatMapResponse;
import com.ticketbooking.event.dto.SeatResponse;
import com.ticketbooking.event.exception.EventErrorCode;
import com.ticketbooking.event.model.Event;
import com.ticketbooking.event.model.EventType;
import com.ticketbooking.event.model.Hall;
import com.ticketbooking.event.model.Seat;
import com.ticketbooking.event.repository.EventRepository;
import com.ticketbooking.event.repository.EventSpecifications;
import com.ticketbooking.event.repository.HallRepository;
import com.ticketbooking.event.repository.SeatRepository;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class EventService {

    static final String NO_OVERLAP_CONSTRAINT = "events_no_overlap";

    private final EventRepository events;
    private final HallRepository halls;
    private final SeatRepository seats;
    private final CatalogProperties properties;
    private final Clock clock;

    public EventService(EventRepository events, HallRepository halls, SeatRepository seats,
                        CatalogProperties properties, Clock clock) {
        this.events = events;
        this.halls = halls;
        this.seats = seats;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Creates a draft event. Two requests for the same hall and overlapping times can pass the
     * pre-check at the same moment; the exclusion constraint then rejects the second insert, and
     * both paths end in the same {@code HALL_OCCUPIED} error.
     */
    @Transactional
    public EventResponse create(CreateEventRequest request) {
        Hall hall = halls.findById(request.hallId()).orElseThrow(() ->
                new BusinessException(EventErrorCode.HALL_NOT_FOUND, "Hall " + request.hallId() + " does not exist"));
        Currency currency = requireSupportedCurrency(request.currency());
        requirePriceForEveryZone(hall.getId(), request.prices());

        Event.Schedule schedule = new Event.Schedule(request.startsAt(), request.endsAt(), request.salesOpenAt());
        Event event = new Event(hall, request.title(), request.type(), schedule, currency, request.prices(), clock.instant());

        if (events.existsOverlapping(hall.getId(), schedule.startsAt(), schedule.endsAt())) {
            throw hallOccupied(hall);
        }
        try {
            events.saveAndFlush(event);
        } catch (DataIntegrityViolationException e) {
            if (violates(e, NO_OVERLAP_CONSTRAINT)) {
                throw hallOccupied(hall);
            }
            throw e;
        }
        return EventResponse.from(event);
    }

    @Transactional(readOnly = true)
    public EventResponse get(UUID id) {
        return EventResponse.from(find(id));
    }

    @Transactional
    public EventResponse publish(UUID id) {
        Event event = find(id);
        event.publish(clock.instant());
        events.flush();
        return EventResponse.from(event);
    }

    @Transactional
    public EventResponse cancel(UUID id) {
        Event event = find(id);
        event.cancel(clock.instant());
        events.flush();
        return EventResponse.from(event);
    }

    /** Public listing: published events only, soonest first. */
    @Transactional(readOnly = true)
    public PageResponse<EventSummary> search(String city, EventType type, Instant from, Instant to, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100),
                Sort.by("startsAt").ascending().and(Sort.by("id")));
        return PageResponse.from(events.findAll(EventSpecifications.publicSearch(city, type, from, to), pageable),
                EventSummary::from);
    }

    /** Seats and zone prices of an event; the booking side builds its inventory from this. */
    @Transactional(readOnly = true)
    public SeatMapResponse seatMap(UUID id) {
        Event event = find(id);
        List<Seat> layout = seats.findByHallIdOrderByRowIndexAscNumberAsc(event.getHall().getId());
        Map<String, Long> perZone = layout.stream()
                .collect(Collectors.groupingBy(Seat::getZone, TreeMap::new, Collectors.counting()));
        List<SeatMapResponse.ZonePrice> zones = perZone.entrySet().stream()
                .map(e -> new SeatMapResponse.ZonePrice(e.getKey(), event.priceOf(e.getKey()).amount(), e.getValue()))
                .toList();
        return new SeatMapResponse(event.getId(), event.getHall().getId(), event.getCurrency(), zones,
                layout.stream().map(SeatResponse::from).toList());
    }

    private Currency requireSupportedCurrency(String code) {
        if (!properties.supportedCurrencies().contains(code)) {
            throw new BusinessException(EventErrorCode.UNSUPPORTED_CURRENCY,
                    "Currency " + code + " is not supported", Map.of("supported", new TreeSet<>(properties.supportedCurrencies())));
        }
        return Currency.getInstance(code);
    }

    private void requirePriceForEveryZone(UUID hallId, Map<String, BigDecimal> prices) {
        Set<String> hallZones = new TreeSet<>(seats.findZones(hallId));
        Set<String> unknown = new TreeSet<>(prices.keySet());
        unknown.removeAll(hallZones);
        if (!unknown.isEmpty()) {
            throw new BusinessException(EventErrorCode.UNKNOWN_ZONE, "The hall has no zone " + unknown,
                    Map.of("unknownZones", unknown, "hallZones", hallZones));
        }
        Set<String> missing = new TreeSet<>(hallZones);
        missing.removeAll(prices.keySet());
        if (!missing.isEmpty()) {
            throw new BusinessException(EventErrorCode.PRICE_MISSING, "No price given for zone " + missing,
                    Map.of("missingZones", missing));
        }
    }

    private static BusinessException hallOccupied(Hall hall) {
        return new BusinessException(EventErrorCode.HALL_OCCUPIED,
                "Hall '" + hall.getName() + "' already has an event at this time", Map.of("hallId", hall.getId()));
    }

    private static boolean violates(DataIntegrityViolationException e, String constraint) {
        String message = NestedExceptionUtils.getMostSpecificCause(e).getMessage();
        return message != null && message.contains(constraint);
    }

    private Event find(UUID id) {
        return events.findById(id).orElseThrow(() ->
                new BusinessException(EventErrorCode.EVENT_NOT_FOUND, "Event " + id + " does not exist"));
    }
}
