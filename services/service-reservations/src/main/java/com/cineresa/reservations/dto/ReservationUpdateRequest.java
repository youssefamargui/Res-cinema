package com.cineresa.reservations.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Modification du nombre de places d'une reservation non encore payee. */
public record ReservationUpdateRequest(

        @Min(value = 1, message = "au moins une place")
        @Max(value = 10, message = "10 places maximum par reservation")
        int nombrePlaces
) {
}
