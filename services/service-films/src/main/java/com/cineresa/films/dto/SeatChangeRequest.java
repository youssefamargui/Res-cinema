package com.cineresa.films.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Corps des opérations internes de stock de places (appelées par service-reservations).
 */
public record SeatChangeRequest(

        @NotNull
        @Min(value = 1, message = "au moins une place")
        Integer nombrePlaces,

        @NotBlank
        @Size(max = 50)
        String reference,

        @Size(max = 100)
        String operationId
) {
    public String effectiveOperationId(String operationType) {
        return operationId == null || operationId.isBlank()
                ? reference + ":" + operationType.toLowerCase(java.util.Locale.ROOT)
                : operationId;
    }
}
