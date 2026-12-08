package com.ticketbooking.event.dto;

import com.ticketbooking.event.model.EventType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** {@code prices} maps every zone of the hall to its ticket price, e.g. {@code {"VIP": 120.00, "STANDARD": 40.00}}. */
public record CreateEventRequest(
        @NotNull UUID hallId,
        @NotBlank @Size(max = 200) String title,
        @NotNull EventType type,
        @NotNull Instant startsAt,
        @NotNull Instant endsAt,
        @NotNull Instant salesOpenAt,
        @NotBlank @Pattern(regexp = "[A-Z]{3}") String currency,
        @NotEmpty Map<@NotBlank String, @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal> prices) {
}
