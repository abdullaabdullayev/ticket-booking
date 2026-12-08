package com.ticketbooking.booking;

import com.ticketbooking.booking.catalog.CatalogSeatMap;
import com.ticketbooking.booking.catalog.EventCatalogClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Base for integration tests: one PostgreSQL container for the whole run. The catalog is mocked,
 * the clock is controllable and the scheduled sweeper is off (tests run it explicitly).
 */
@SpringBootTest(properties = {"booking.sweeper.enabled=false", "spring.datasource.hikari.maximum-pool-size=20"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@Import(IntegrationTest.ClockConfig.class)
public abstract class IntegrationTest {

    @ServiceConnection
    protected static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    protected static final BigDecimal VIP_PRICE = new BigDecimal("100.00");
    protected static final BigDecimal STANDARD_PRICE = new BigDecimal("40.00");

    @TestConfiguration
    static class ClockConfig {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock();
        }
    }

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected MutableClock clock;

    @MockitoBean
    protected EventCatalogClient catalog;

    /**
     * Opens a new event for sale with {@code rows} rows of {@code seatsPerRow} seats; row "R1" is VIP,
     * the rest STANDARD. Returns the seat ids in row order.
     */
    protected OpenedEvent openEvent(int rows, int seatsPerRow) throws Exception {
        UUID eventId = UUID.randomUUID();
        List<CatalogSeatMap.Seat> seats = new ArrayList<>();
        for (int r = 1; r <= rows; r++) {
            for (int n = 1; n <= seatsPerRow; n++) {
                seats.add(new CatalogSeatMap.Seat(UUID.randomUUID(), "R" + r, n, r == 1 ? "VIP" : "STANDARD"));
            }
        }
        when(catalog.seatMap(eventId)).thenReturn(new CatalogSeatMap(eventId, "AZN",
                List.of(new CatalogSeatMap.ZonePrice("VIP", VIP_PRICE), new CatalogSeatMap.ZonePrice("STANDARD", STANDARD_PRICE)),
                seats));
        mvc.perform(post("/api/v1/inventory/" + eventId)).andExpect(status().isOk());
        return new OpenedEvent(eventId, seats.stream().map(CatalogSeatMap.Seat::id).toList());
    }

    protected record OpenedEvent(UUID id, List<UUID> seats) {

        public UUID seat(int index) {
            return seats.get(index);
        }
    }
}
