package com.cineresa.reservations.client.dto;

/** Etat du stock de places apres une reservation ou une liberation. */
public record SeatStockDto(Long projectionId, int placesTotales, int placesRestantes, String statut) {
}
