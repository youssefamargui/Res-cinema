package com.cineresa.reservations.client.dto;

/** Vue partielle d'un film, utile a la consultation enrichie. */
public record MovieDto(Long id, String titre, int dureeMinutes, String genre, int ageMinimum) {
}
