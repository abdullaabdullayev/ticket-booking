package com.ticketbooking.booking.service;

import com.ticketbooking.booking.catalog.CatalogSeatMap;
import com.ticketbooking.booking.catalog.EventCatalogClient;
import com.ticketbooking.booking.dto.AvailabilityResponse;
import com.ticketbooking.booking.dto.InventoryResponse;
import com.ticketbooking.booking.dto.SeatView;
import com.ticketbooking.booking.exception.BookingErrorCode;
import com.ticketbooking.booking.model.SeatStatus;
import com.ticketbooking.booking.repository.EventSeatRepository;
import com.ticketbooking.booking.repository.InventoryRepository;
import com.ticketbooking.common.error.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class InventoryService {

    private final EventCatalogClient catalog;
    private final InventoryRepository inventory;
    private final EventSeatRepository seats;
    private final Clock clock;

    public InventoryService(EventCatalogClient catalog, InventoryRepository inventory, EventSeatRepository seats, Clock clock) {
        this.catalog = catalog;
        this.inventory = inventory;
        this.seats = seats;
        this.clock = clock;
    }

    /**
     * Copies the event's seats and prices from the catalog into sellable inventory. Idempotent.
     * Stage 4 triggers this from the {@code event.published} message instead of an admin call.
     */
    @Transactional
    public InventoryResponse open(UUID eventId) {
        CatalogSeatMap seatMap = catalog.seatMap(eventId);
        Map<String, BigDecimal> priceByZone = seatMap.zones().stream()
                .collect(Collectors.toMap(CatalogSeatMap.ZonePrice::zone, CatalogSeatMap.ZonePrice::price));
        inventory.insertSeats(eventId, seatMap.currency(), seatMap.seats(), priceByZone);
        return new InventoryResponse(eventId, seats.countByIdEventId(eventId));
    }

    @Transactional(readOnly = true)
    public AvailabilityResponse availability(UUID eventId) {
        Instant now = clock.instant();
        List<SeatView> views = seats.findAllOfEvent(eventId).stream().map(s -> SeatView.of(s, now)).toList();
        if (views.isEmpty()) {
            throw new BusinessException(BookingErrorCode.INVENTORY_NOT_OPEN, "Event " + eventId + " is not on sale");
        }
        Map<SeatStatus, Long> counts = views.stream().collect(Collectors.groupingBy(SeatView::status, Collectors.counting()));
        return new AvailabilityResponse(eventId, counts.getOrDefault(SeatStatus.AVAILABLE, 0L),
                counts.getOrDefault(SeatStatus.HELD, 0L), counts.getOrDefault(SeatStatus.SOLD, 0L), views);
    }
}
