package com.cineresa.payments.client.dto;

import java.math.BigDecimal;

/** Vue partielle d'une reservation, telle que fournie par service-reservations. */
public record ReservationDto(
        Long id,
        String reference,
        Long userId,
        Long projectionId,
        int nombrePlaces,
        BigDecimal montant,
        String codeQR,
        Long paymentId,
        String statut
) {
}
