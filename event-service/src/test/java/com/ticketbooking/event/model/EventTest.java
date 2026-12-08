package com.ticketbooking.event.model;

import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.money.Money;
import com.ticketbooking.event.exception.EventErrorCode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Currency;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EventTest {

    private static final Instant NOW = Instant.parse("2027-03-01T10:00:00Z");
    private static final Currency AZN = Currency.getInstance("AZN");

    private final Hall hall = new Hall(new Venue("Green Theatre", "Baku", null, NOW), "Main", 100, NOW);

    private Event event(Instant startsAt) {
        return new Event(hall, "Jazz Night", EventType.CONCERT,
                new Event.Schedule(startsAt, startsAt.plus(Duration.ofHours(2)), NOW),
                AZN, Map.of("VIP", new BigDecimal("120"), "STANDARD", new BigDecimal("40.5")), NOW);
    }

    @Test
    void newEventIsDraftWithPricesInCurrencyScale() {
        Event event = event(NOW.plus(Duration.ofDays(30)));

        assertThat(event.getStatus()).isEqualTo(EventStatus.DRAFT);
        assertThat(event.priceOf("STANDARD")).isEqualTo(Money.of("40.50", "AZN"));
        assertThat(event.getPrices().get("VIP")).isEqualTo(new BigDecimal("120.00"));
    }

    @Test
    void publishAndCancel() {
        Event event = event(NOW.plus(Duration.ofDays(30)));

        event.publish(NOW);
        assertThat(event.getStatus()).isEqualTo(EventStatus.PUBLISHED);

        event.cancel(NOW);
        assertThat(event.getStatus()).isEqualTo(EventStatus.CANCELLED);
    }

    @Test
    void onlyDraftCanBePublished() {
        Event event = event(NOW.plus(Duration.ofDays(30)));
        event.publish(NOW);

        assertThatThrownBy(() -> event.publish(NOW))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(EventErrorCode.EVENT_NOT_DRAFT));
    }

    @Test
    void cancellingTwiceIsRejected() {
        Event event = event(NOW.plus(Duration.ofDays(30)));
        event.cancel(NOW);

        assertThatThrownBy(() -> event.cancel(NOW))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(EventErrorCode.EVENT_ALREADY_CANCELLED));
    }

    @Test
    void startedEventCannotBePublishedOrCancelled() {
        Instant startsAt = NOW.plus(Duration.ofDays(1));
        Event event = event(startsAt);
        Instant afterStart = startsAt.plusSeconds(1);

        assertThatThrownBy(() -> event.publish(afterStart))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(EventErrorCode.EVENT_ALREADY_STARTED));
        assertThatThrownBy(() -> event.cancel(afterStart))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(EventErrorCode.EVENT_ALREADY_STARTED));
    }

    @Test
    void scheduleMustBeConsistent() {
        Instant start = NOW.plus(Duration.ofDays(10));

        assertInvalid(new Event.Schedule(NOW.minusSeconds(1), start, NOW.minus(Duration.ofDays(1))));
        assertInvalid(new Event.Schedule(start, start, NOW));
        assertInvalid(new Event.Schedule(start, start.plus(Duration.ofHours(1)), start));
    }

    private void assertInvalid(Event.Schedule schedule) {
        assertThatThrownBy(() -> new Event(hall, "x", EventType.MOVIE, schedule, AZN, Map.of(), NOW))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(EventErrorCode.INVALID_SCHEDULE));
    }
}
