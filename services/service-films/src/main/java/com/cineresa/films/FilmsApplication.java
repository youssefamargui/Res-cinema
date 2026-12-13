package com.cineresa.films;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Catalogue des films et planification des séances (séances = Projection).
 * Jalon V1 : CRUD autonome. Jalon V4 : réservation atomique des places.
 */
@SpringBootApplication
public class FilmsApplication {

    public static void main(String[] args) {
        SpringApplication.run(FilmsApplication.class, args);
    }
}
