package com.cineresa.films.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MovieRequest(

        @NotBlank(message = "le titre est obligatoire")
        @Size(max = 150, message = "le titre ne doit pas dépasser 150 caractères")
        String titre,

        @Min(value = 1, message = "la durée doit être supérieure à 0")
        int dureeMinutes,

        @NotBlank(message = "le genre est obligatoire")
        String genre,

        @Min(value = 0, message = "l'âge minimum ne peut pas être négatif")
        int ageMinimum,

        @Size(max = 500, message = "le synopsis ne doit pas dépasser 500 caractères")
        String synopsis
) {
}
