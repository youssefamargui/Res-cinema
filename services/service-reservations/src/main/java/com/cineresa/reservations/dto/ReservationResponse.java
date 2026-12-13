package com.cineresa.reservations.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.cineresa.reservations.domain.Reservation;
import com.cineresa.reservations.domain.StatutReservation;

public record ReservationResponse(
        Long id,
        String reference,
        Long userId,
        Long projectionId,
        int nombrePlaces,
        BigDecimal montant,
        String codeQR,
        Long paymentId,
        StatutReservation statut,
        LocalDateTime dateCreation
) {
    public static ReservationResponse from(Reservation r) {
        return new ReservationResponse(r.getId(), r.getReference(), r.getUserId(), r.getProjectionId(),
                r.getNombrePlaces(), r.getMontant(), r.getCodeQR(), r.getPaymentId(),
                r.getStatut(), r.getDateCreation());
    }
}
