package com.ticketbooking.booking.repository;

import com.ticketbooking.booking.catalog.CatalogSeatMap;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Bulk creation of an event's seat rows; plain JDBC because a stadium has tens of thousands of them. */
@Repository
public class InventoryRepository {

    private static final int BATCH = 1000;

    private final JdbcTemplate jdbc;

    public InventoryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Inserts missing seats and skips existing ones, so opening an event twice (or twice at once) is harmless. */
    public void insertSeats(UUID eventId, String currency, List<CatalogSeatMap.Seat> seats, Map<String, BigDecimal> priceByZone) {
        for (int from = 0; from < seats.size(); from += BATCH) {
            List<CatalogSeatMap.Seat> chunk = seats.subList(from, Math.min(from + BATCH, seats.size()));
            jdbc.batchUpdate("""
                            insert into event_seat (event_id, seat_id, row_label, seat_number, zone, price, currency, status)
                            values (?, ?, ?, ?, ?, ?, ?, 'AVAILABLE')
                            on conflict (event_id, seat_id) do nothing
                            """, chunk, chunk.size(), (ps, seat) -> {
                        ps.setObject(1, eventId);
                        ps.setObject(2, seat.id());
                        ps.setString(3, seat.row());
                        ps.setInt(4, seat.number());
                        ps.setString(5, seat.zone());
                        ps.setBigDecimal(6, priceByZone.get(seat.zone()));
                        ps.setString(7, currency);
                    });
        }
    }
}
