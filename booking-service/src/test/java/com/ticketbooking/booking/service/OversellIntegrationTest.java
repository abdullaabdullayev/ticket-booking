package com.ticketbooking.booking.service;

import com.ticketbooking.booking.IntegrationTest;
import com.ticketbooking.booking.dto.HoldRequest;
import com.ticketbooking.booking.dto.HoldResponse;
import com.ticketbooking.booking.lock.LockStrategy;
import com.ticketbooking.booking.model.EventSeat;
import com.ticketbooking.booking.model.SeatStatus;
import com.ticketbooking.booking.repository.EventSeatRepository;
import com.ticketbooking.booking.repository.TicketRepository;
import com.ticketbooking.common.error.BusinessException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.ConcurrencyFailureException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The core guarantee, checked for every lock strategy: many buyers racing for the same seats at
 * the same instant never end up with a seat held or sold twice.
 */
class OversellIntegrationTest extends IntegrationTest {

    private static final int THREADS = 32;

    @Autowired
    private HoldService holdService;

    @Autowired
    private EventSeatRepository seats;

    @Autowired
    private TicketRepository tickets;

    @ParameterizedTest
    @EnumSource(LockStrategy.class)
    void manyBuyersSameSeatsExactlyOneWins(LockStrategy strategy) throws Exception {
        OpenedEvent event = openEvent(1, 10);
        List<UUID> wanted = List.of(event.seat(3), event.seat(4));
        int buyers = 60;

        Outcome outcome = race(buyers, i -> new Attempt("buyer-" + i, new HoldRequest(event.id(), wanted)), strategy);

        assertThat(outcome.unexpected).isEmpty();
        assertThat(outcome.winners).hasSize(1);
        assertThat(outcome.losers).hasSize(buyers - 1);
        UUID winningHold = outcome.winners.getFirst().id();
        assertThat(seats.findSeats(event.id(), wanted))
                .allSatisfy(seat -> {
                    assertThat(seat.getStatus()).isEqualTo(SeatStatus.HELD);
                    assertThat(seat.getHoldId()).isEqualTo(winningHold);
                });
        assertThat(seats.findAllOfEvent(event.id()).stream().filter(s -> s.getStatus() == SeatStatus.HELD)).hasSize(2);
    }

    @ParameterizedTest
    @EnumSource(LockStrategy.class)
    void overlappingRandomRequestsNeverOversell(LockStrategy strategy) throws Exception {
        OpenedEvent event = openEvent(3, 10); // 30 seats
        int buyers = 150;
        Random random = new Random(42);
        List<List<UUID>> requests = new ArrayList<>();
        for (int i = 0; i < buyers; i++) {
            List<UUID> shuffled = new ArrayList<>(event.seats());
            Collections.shuffle(shuffled, random);
            requests.add(shuffled.subList(0, 1 + random.nextInt(4))); // 1..4 seats, in random order
        }

        Outcome outcome = race(buyers, i -> new Attempt("buyer-" + i, new HoldRequest(event.id(), requests.get(i))), strategy);
        assertThat(outcome.unexpected).isEmpty();

        // every held seat belongs to exactly one winning hold, and every winning hold got all its seats
        Map<UUID, UUID> holdOfSeat = new HashMap<>();
        for (HoldResponse winner : outcome.winners) {
            for (var seat : winner.seats()) {
                UUID previous = holdOfSeat.put(seat.seatId(), winner.id());
                assertThat(previous).as("seat %s given to two holds", seat.seatId()).isNull();
            }
        }
        List<EventSeat> held = seats.findAllOfEvent(event.id()).stream()
                .filter(s -> s.getStatus() == SeatStatus.HELD).toList();
        assertThat(held).hasSize(holdOfSeat.size());
        held.forEach(seat -> assertThat(seat.getHoldId()).isEqualTo(holdOfSeat.get(seat.getSeatId())));

        // all winners pay at the same time: one ticket per seat, never more
        Set<String> confirmFailures = ConcurrentHashMap.newKeySet();
        try (ExecutorService pool = Executors.newFixedThreadPool(THREADS)) {
            List<Future<?>> futures = new ArrayList<>();
            for (HoldResponse winner : outcome.winners) {
                futures.add(pool.submit(() -> {
                    try {
                        holdService.confirm(outcome.customerOf.get(winner.id()), winner.id());
                    } catch (RuntimeException e) {
                        confirmFailures.add(e.toString());
                    }
                }));
            }
            for (Future<?> f : futures) {
                f.get();
            }
        }
        assertThat(confirmFailures).isEmpty();
        assertThat(tickets.countByEventId(event.id())).isEqualTo(holdOfSeat.size());
        assertThat(seats.findAllOfEvent(event.id()).stream().filter(s -> s.getStatus() == SeatStatus.SOLD))
                .hasSize(holdOfSeat.size());
    }

    private record Attempt(String customer, HoldRequest request) {
    }

    private static final class Outcome {
        final List<HoldResponse> winners = new CopyOnWriteArrayList<>();
        final List<String> losers = new CopyOnWriteArrayList<>();
        final List<Throwable> unexpected = new CopyOnWriteArrayList<>();
        final Map<UUID, String> customerOf = new ConcurrentHashMap<>();
    }

    /** Starts all buyers behind one latch so their requests hit the database together. */
    private Outcome race(int buyers, Function<Integer, Attempt> attempts, LockStrategy strategy) throws Exception {
        Outcome outcome = new Outcome();
        CountDownLatch go = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(THREADS)) {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < buyers; i++) {
                Attempt attempt = attempts.apply(i);
                futures.add(pool.submit(() -> {
                    go.await();
                    try {
                        HoldResponse hold = holdService.hold(attempt.customer(), attempt.request(), strategy);
                        outcome.winners.add(hold);
                        outcome.customerOf.put(hold.id(), attempt.customer());
                    } catch (BusinessException e) {
                        outcome.losers.add(e.getErrorCode().code());
                    } catch (ConcurrencyFailureException e) {
                        // lost every retry; acceptable under contention, the seat simply went to someone else
                        outcome.losers.add("CONCURRENT_MODIFICATION");
                    } catch (RuntimeException e) {
                        outcome.unexpected.add(e);
                    }
                    return null;
                }));
            }
            go.countDown();
            for (Future<?> f : futures) {
                f.get();
            }
        }
        assertThat(outcome.losers).allMatch(code -> code.equals("SEATS_UNAVAILABLE") || code.equals("CONCURRENT_MODIFICATION"));
        return outcome;
    }
}
