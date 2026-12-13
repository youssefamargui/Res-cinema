package com.cineresa.reservations.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.cineresa.reservations.client.dto.MovieDto;
import com.cineresa.reservations.client.dto.PaymentDto;
import com.cineresa.reservations.client.dto.ProjectionDto;
import com.cineresa.reservations.client.dto.UserDto;
import com.cineresa.reservations.domain.StatutReservation;

/**
 * Consultation ENRICHIE exigee par la V4 : la reservation agrege l'utilisateur,
 * le film, la seance et le paiement, chacun obtenu par OpenFeign.
 */
public record ReservationDetailsResponse(
        Long id,
        String reference,
        StatutReservation statut,
        int nombrePlaces,
        BigDecimal montant,
        String codeQR,
        LocalDateTime dateCreation,
        UserDto spectateur,
        MovieDto film,
        ProjectionDto seance,
        PaymentDto paiement
) {
}
