package com.cineresa.films.exception;

import java.time.LocalDateTime;

/**
 * Format d'erreur unifié (section 5.7 du cahier des charges).
 */
public record ErrorResponse(
        LocalDateTime timestamp,
        int status,
        String error,
        String code,
        String message,
        String path
) {
}
