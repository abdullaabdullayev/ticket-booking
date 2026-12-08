package com.ticketbooking.booking.catalog;

import java.util.UUID;

/** Read access to event-service. */
public interface EventCatalogClient {

    /** @throws com.ticketbooking.common.error.BusinessException {@code EVENT_NOT_FOUND} if the catalog does not know the event */
    CatalogSeatMap seatMap(UUID eventId);
}
