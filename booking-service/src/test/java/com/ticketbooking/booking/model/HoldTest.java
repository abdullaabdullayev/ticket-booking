package com.ticketbooking.booking.model;

import com.ticketbooking.booking.exception.BookingErrorCode;
import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.money.Money;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HoldTest {

    private static final Instant NOW = Instant.parse("2027-05-01T12:00:00Z");
    private static final Duration TTL = Duration.ofMinutes(10);

    private Hold newHold() {
        return new Hold(UUID.randomUUID(), UUID.randomUUID(), "customer-1", Set.of(UUID.randomUUID()),
                Money.of("80.00", "AZN"), NOW.plus(TTL), NOW);
    }

    @Test
    void confirmBeforeExpiry() {
        Hold hold = newHold();

        hold.confirm(NOW.plus(TTL).minusSeconds(1));

        assertThat(hold.getStatus()).isEqualTo(HoldStatus.CONFIRMED);
    }

    @Test
    void confirmAtOrAfterExpiryIsRejected() {
        Hold hold = newHold();

        assertThatThrownBy(() -> hold.confirm(NOW.plus(TTL)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(BookingErrorCode.HOLD_EXPIRED));
        assertThat(hold.getStatus()).isEqualTo(HoldStatus.ACTIVE);
    }

    @Test
    void closedHoldCannotChangeAgain() {
        Hold hold = newHold();
        hold.release(NOW);

        assertThatThrownBy(() -> hold.confirm(NOW))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(BookingErrorCode.HOLD_NOT_ACTIVE));
        assertThatThrownBy(() -> hold.expire(NOW))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(BookingErrorCode.HOLD_NOT_ACTIVE));
    }

    @Test
    void totalKeepsCurrency() {
        assertThat(newHold().getTotal()).isEqualTo(Money.of("80", "AZN"));
    }
}
