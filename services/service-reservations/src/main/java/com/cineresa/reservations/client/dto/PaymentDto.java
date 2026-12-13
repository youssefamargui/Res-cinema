package com.cineresa.reservations.client.dto;

import java.math.BigDecimal;

/** Vue partielle d'un paiement. */
public record PaymentDto(
        Long id,
        Long reservationId,
        BigDecimal montant,
        String moyen,
        String statut,
        String referenceExterne
) {
}
