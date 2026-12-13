package com.cineresa.reservations.client.dto;

import java.math.BigDecimal;

/** Demande d'encaissement adressee a service-paiements. */
public record PaymentRequest(Long reservationId, BigDecimal montant, String moyen) {
}
