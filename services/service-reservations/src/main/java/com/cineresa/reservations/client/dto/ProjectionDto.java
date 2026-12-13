package com.cineresa.reservations.client.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Vue partielle d'une seance fournie par service-films. */
public record ProjectionDto(
        Long id,
        Long filmId,
        String nomSalle,
        LocalDateTime dateHeure,
        BigDecimal tarifUnitaire,
        int placesTotales,
        int placesRestantes,
        String statut
) {
}
