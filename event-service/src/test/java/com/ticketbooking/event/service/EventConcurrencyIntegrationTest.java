package com.ticketbooking.event.service;

import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.event.IntegrationTest;
import com.ticketbooking.event.dto.CreateEventRequest;
import com.ticketbooking.event.exception.EventErrorCode;
import com.ticketbooking.event.model.Event;
import com.ticketbooking.event.model.EventStatus;
import com.ticketbooking.event.model.EventType;
import com.ticketbooking.event.repository.EventRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EventConcurrencyIntegrationTest extends IntegrationTest {

    @Autowired
    private EventService eventService;

    @Autowired
    private EventRepository eventRepository;

    /**
     * Many organisers try to book the same hall for overlapping times at the same instant.
     * Several of them pass the pre-check together; the exclusion constraint must still let exactly one win.
     */
    @Test
    void concurrentOverlappingEventsInOneHallExactlyOneWins() throws Exception {
        UUID hallId = createHall(createVenue("Baku"));
        Instant start = daysFromNow(70);
        int organisers = 16;
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger created = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        List<Throwable> unexpected = new ArrayList<>();

        try (ExecutorService pool = Executors.newFixedThreadPool(organisers)) {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < organisers; i++) {
                Instant myStart = start.plus(Duration.ofMinutes(i)); // all ranges overlap each other
                futures.add(pool.submit(() -> {
                    go.await();
                    try {
                        eventService.create(request(hallId, myStart));
                        created.incrementAndGet();
                    } catch (BusinessException e) {
                        if (e.getErrorCode() == EventErrorCode.HALL_OCCUPIED) {
                            rejected.incrementAndGet();
                        } else {
                            synchronized (unexpected) { unexpected.add(e); }
                        }
                    } catch (RuntimeException e) {
                        synchronized (unexpected) { unexpected.add(e); }
                    }
                    return null;
                }));
            }
            go.countDown();
            for (Future<?> f : futures) {
                f.get();
            }
        }

        assertThat(unexpected).isEmpty();
        assertThat(created.get()).isEqualTo(1);
        assertThat(rejected.get()).isEqualTo(organisers - 1);
    }

    /** Two admins load the same event; the one who saves second must not overwrite the first. */
    @Test
    void staleUpdateIsRejectedByOptimisticLock() throws Exception {
        UUID eventId = createEvent(createHall(createVenue("Baku")), daysFromNow(80));
        Event adminA = eventRepository.findById(eventId).orElseThrow();
        Event adminB = eventRepository.findById(eventId).orElseThrow();

        adminA.publish(Instant.now());
        eventRepository.save(adminA);

        adminB.cancel(Instant.now());
        assertThatThrownBy(() -> eventRepository.save(adminB))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        assertThat(eventRepository.findById(eventId).orElseThrow().getStatus()).isEqualTo(EventStatus.PUBLISHED);
    }

    private static CreateEventRequest request(UUID hallId, Instant start) {
        return new CreateEventRequest(hallId, "Sold-out Show", EventType.CONCERT, start, start.plus(Duration.ofHours(2)),
                start.minus(Duration.ofDays(1)), "AZN",
                Map.of("VIP", new BigDecimal("100.00"), "STANDARD", new BigDecimal("50.00")));
    }
}
