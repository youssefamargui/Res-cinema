package com.cineresa.films;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * Catalogue des films et planification des séances (séances = Projection).
 * Jalon V1 : CRUD autonome. Jalon V4 : réservation atomique des places.
 */
@SpringBootApplication
@EnableDiscoveryClient
public class FilmsApplication {

    public static void main(String[] args) {
        SpringApplication.run(FilmsApplication.class, args);
    }
}
