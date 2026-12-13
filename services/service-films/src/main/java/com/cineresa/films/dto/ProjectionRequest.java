package com.cineresa.films.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ProjectionRequest(

        @NotNull(message = "le film est obligatoire")
        Long filmId,

        @NotBlank(message = "la salle est obligatoire")
        String nomSalle,

        @NotNull(message = "la date et l'heure sont obligatoires")
        @Future(message = "la séance doit être planifiée dans le futur")
        LocalDateTime dateHeure,

        @NotNull(message = "le tarif est obligatoire")
        @DecimalMin(value = "0.0", message = "le tarif ne peut pas être négatif")
        BigDecimal tarifUnitaire,

        @Min(value = 1, message = "une séance doit avoir au moins une place")
        int placesTotales
) {
}
