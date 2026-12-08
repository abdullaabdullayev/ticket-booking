package com.ticketbooking.booking.catalog;

import com.ticketbooking.booking.config.BookingProperties;
import com.ticketbooking.booking.exception.BookingErrorCode;
import com.ticketbooking.common.error.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.UUID;

@Component
public class RestEventCatalogClient implements EventCatalogClient {

    private final RestClient restClient;

    public RestEventCatalogClient(RestClient.Builder builder, BookingProperties properties) {
        this.restClient = builder.baseUrl(properties.catalog().baseUrl().toString()).build();
    }

    @Override
    public CatalogSeatMap seatMap(UUID eventId) {
        return restClient.get()
                .uri("/api/v1/events/{id}/seat-map", eventId)
                .retrieve()
                .onStatus(status -> status.value() == HttpStatus.NOT_FOUND.value(), (request, response) -> {
                    throw new BusinessException(BookingErrorCode.EVENT_NOT_FOUND, "Event " + eventId + " is not in the catalog");
                })
                .body(CatalogSeatMap.class);
    }
}
