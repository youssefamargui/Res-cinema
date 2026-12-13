package com.cineresa.films.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.cineresa.films.domain.Projection;
import com.cineresa.films.domain.StatutProjection;

public record ProjectionResponse(
        Long id,
        Long filmId,
        String nomSalle,
        LocalDateTime dateHeure,
        BigDecimal tarifUnitaire,
        int placesTotales,
        int placesRestantes,
        StatutProjection statut
) {
    public static ProjectionResponse from(Projection p) {
        return new ProjectionResponse(p.getId(), p.getFilmId(), p.getNomSalle(), p.getDateHeure(),
                p.getTarifUnitaire(), p.getPlacesTotales(), p.getPlacesRestantes(), p.getStatut());
    }
}
