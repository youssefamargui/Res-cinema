package com.cineresa.films.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Corps des opérations internes de stock de places (appelées par service-reservations).
 */
public record SeatChangeRequest(

        @NotNull
        @Min(value = 1, message = "au moins une place")
        Integer nombrePlaces,

        String reference
) {
}
