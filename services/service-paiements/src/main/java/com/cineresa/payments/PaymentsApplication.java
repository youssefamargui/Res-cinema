package com.cineresa.payments;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * Encaissements et remboursements.
 * <p>V4 : Payment + verification de la reservation par OpenFeign.
 * <p>V5 : publication de payment.refunded.
 */
@SpringBootApplication
@EnableDiscoveryClient
@EnableFeignClients
public class PaymentsApplication {

    public static void main(String[] args) {
        SpringApplication.run(PaymentsApplication.class, args);
    }
}
