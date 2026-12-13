package com.cineresa.reservations;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Prise et cycle de vie des reservations (service principal du projet).
 * <p>V4 : Reservation + validation distante (utilisateurs, films) + encaissement (paiements)
 * par OpenFeign, avec compensations.
 * <p>V5 : publication des evenements metier vers RabbitMQ.
 * <p>V7 : orchestration de la saga Kafka.
 */
@SpringBootApplication
@EnableDiscoveryClient
@EnableFeignClients
@EnableScheduling
public class ReservationsApplication {

    public static void main(String[] args) {
        SpringApplication.run(ReservationsApplication.class, args);
    }
}
