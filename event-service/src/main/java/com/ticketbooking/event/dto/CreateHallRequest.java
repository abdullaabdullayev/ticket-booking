package com.ticketbooking.event.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * A hall layout, described row by row:
 * <pre>
 * { "name": "Main Hall",
 *   "rows": [ { "label": "A", "zone": "VIP", "seats": 12 },
 *             { "label": "B", "zone": "STANDARD", "seats": 16 } ] }
 * </pre>
 * Seats in a row are numbered from 1.
 */
public record CreateHallRequest(
        @NotBlank @Size(max = 80) String name,
        @NotEmpty @Size(max = 200) List<@Valid @NotNull Row> rows) {

    public record Row(
            @NotBlank @Size(max = 8) @Pattern(regexp = "[A-Za-z0-9]+") String label,
            @NotBlank @Size(max = 32) @Pattern(regexp = "[A-Z][A-Z0-9_]*", message = "must be upper case, e.g. VIP") String zone,
            @Min(1) @Max(200) int seats) {
    }
}
