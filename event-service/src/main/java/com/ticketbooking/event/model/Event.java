package com.ticketbooking.event.model;

import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.money.Money;
import com.ticketbooking.event.exception.EventErrorCode;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * A concert, screening or match in one hall at one time, with a price per seat zone.
 * <p>
 * {@code version} gives optimistic locking: if an organiser publishes while another cancels,
 * the second write fails instead of silently overwriting the first.
 */
@Entity
@Table(name = "events")
public class Event extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "hall_id", nullable = false, updatable = false)
    private Hall hall;

    @Column(nullable = false)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EventType type;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Column(name = "sales_open_at", nullable = false)
    private Instant salesOpenAt;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EventStatus status;

    @Version
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "event_prices", joinColumns = @JoinColumn(name = "event_id"))
    @MapKeyColumn(name = "zone")
    @Column(name = "amount", nullable = false)
    private Map<String, BigDecimal> prices = new HashMap<>();

    protected Event() {
        // for JPA
    }

    public Event(Hall hall, String title, EventType type, Schedule schedule, Currency currency,
                 Map<String, BigDecimal> prices, Instant now) {
        this.hall = Objects.requireNonNull(hall);
        this.title = Objects.requireNonNull(title).strip();
        this.type = Objects.requireNonNull(type);
        schedule.requireValid(now);
        this.startsAt = schedule.startsAt();
        this.endsAt = schedule.endsAt();
        this.salesOpenAt = schedule.salesOpenAt();
        this.currency = currency.getCurrencyCode();
        prices.forEach((zone, amount) -> this.prices.put(zone, new Money(amount, currency).amount()));
        this.status = EventStatus.DRAFT;
        this.createdAt = now;
    }

    /** Makes the event visible to buyers. Only a draft that has not started can be published. */
    public void publish(Instant now) {
        if (status != EventStatus.DRAFT) {
            throw new BusinessException(EventErrorCode.EVENT_NOT_DRAFT, "Only a draft can be published, event is " + status);
        }
        requireNotStarted(now);
        status = EventStatus.PUBLISHED;
        publishedAt = now;
    }

    /** Cancels the event and frees its time slot in the hall. */
    public void cancel(Instant now) {
        if (status == EventStatus.CANCELLED) {
            throw new BusinessException(EventErrorCode.EVENT_ALREADY_CANCELLED, "Event is already cancelled");
        }
        requireNotStarted(now);
        status = EventStatus.CANCELLED;
        cancelledAt = now;
    }

    private void requireNotStarted(Instant now) {
        if (!startsAt.isAfter(now)) {
            throw new BusinessException(EventErrorCode.EVENT_ALREADY_STARTED, "Event started at " + startsAt);
        }
    }

    public Money priceOf(String zone) {
        BigDecimal amount = prices.get(zone);
        if (amount == null) {
            throw new IllegalArgumentException("No price for zone " + zone);
        }
        return new Money(amount, Currency.getInstance(currency));
    }

    public Hall getHall() {
        return hall;
    }

    public String getTitle() {
        return title;
    }

    public EventType getType() {
        return type;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public Instant getSalesOpenAt() {
        return salesOpenAt;
    }

    public String getCurrency() {
        return currency;
    }

    public EventStatus getStatus() {
        return status;
    }

    public long getVersion() {
        return version;
    }

    public Map<String, BigDecimal> getPrices() {
        return Map.copyOf(prices);
    }

    /** When the event runs and when tickets go on sale. */
    public record Schedule(Instant startsAt, Instant endsAt, Instant salesOpenAt) {

        public Schedule {
            Objects.requireNonNull(startsAt, "startsAt must not be null");
            Objects.requireNonNull(endsAt, "endsAt must not be null");
            Objects.requireNonNull(salesOpenAt, "salesOpenAt must not be null");
        }

        void requireValid(Instant now) {
            if (!startsAt.isAfter(now)) {
                throw new BusinessException(EventErrorCode.INVALID_SCHEDULE, "Event must start in the future");
            }
            if (!endsAt.isAfter(startsAt)) {
                throw new BusinessException(EventErrorCode.INVALID_SCHEDULE, "Event must end after it starts");
            }
            if (!salesOpenAt.isBefore(startsAt)) {
                throw new BusinessException(EventErrorCode.INVALID_SCHEDULE, "Sales must open before the event starts");
            }
        }
    }
}
