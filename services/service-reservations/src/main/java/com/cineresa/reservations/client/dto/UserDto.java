package com.cineresa.reservations.client.dto;

/** Vue partielle de service-utilisateurs (aucune FK, uniquement des donnees de controle). */
public record UserDto(Long id, String nom, String email, String role, boolean actif) {
}
