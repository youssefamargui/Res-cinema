package com.cineresa.films.dto;

import com.cineresa.films.domain.Projection;
import com.cineresa.films.domain.StatutProjection;

public record AvailabilityResponse(
        Long projectionId,
        int placesTotales,
        int placesRestantes,
        StatutProjection statut
) {
    public static AvailabilityResponse from(Projection p) {
        return new AvailabilityResponse(p.getId(), p.getPlacesTotales(), p.getPlacesRestantes(), p.getStatut());
    }
}
