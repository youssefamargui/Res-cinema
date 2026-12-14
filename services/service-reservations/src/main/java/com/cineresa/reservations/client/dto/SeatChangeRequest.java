package com.cineresa.reservations.client.dto;

/** Corps des operations internes de stock de places de service-films. */
public record SeatChangeRequest(int nombrePlaces, String reference, String operationId) {
}
