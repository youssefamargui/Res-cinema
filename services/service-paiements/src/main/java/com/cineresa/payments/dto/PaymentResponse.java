package com.cineresa.payments.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.cineresa.payments.domain.Payment;
import com.cineresa.payments.domain.StatutPayment;

public record PaymentResponse(
        Long id,
        Long reservationId,
        BigDecimal montant,
        String moyen,
        StatutPayment statut,
        String referenceExterne,
        LocalDateTime datePaiement
) {
    public static PaymentResponse from(Payment p) {
        return new PaymentResponse(p.getId(), p.getReservationId(), p.getMontant(),
                p.getMoyen().name(), p.getStatut(), p.getReferenceExterne(), p.getDatePaiement());
    }
}
