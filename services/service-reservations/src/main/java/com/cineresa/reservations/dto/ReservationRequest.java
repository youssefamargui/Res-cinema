package com.cineresa.reservations.dto;

import com.cineresa.reservations.domain.MoyenPaiement;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record ReservationRequest(

        @NotNull(message = "le spectateur est obligatoire")
        Long userId,

        @NotNull(message = "la seance est obligatoire")
        Long projectionId,

        @Min(value = 1, message = "au moins une place")
        @jakarta.validation.constraints.Max(value = 10, message = "10 places maximum par reservation")
        int nombrePlaces,

        @NotNull(message = "le moyen de paiement est obligatoire")
        MoyenPaiement moyen
) {
}
