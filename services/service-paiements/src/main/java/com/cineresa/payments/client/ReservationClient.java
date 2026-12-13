package com.cineresa.payments.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import com.cineresa.payments.client.dto.ReservationDto;
import com.cineresa.payments.client.dto.ReservationContactDto;
import com.cineresa.payments.remote.FeignConfig;

/**
 * Verification de la reservation avant encaissement (exigence V4 : le paiement verifie
 * par OpenFeign que la reservation existe et est payable).
 */
@FeignClient(name = "service-reservations", configuration = FeignConfig.class)
public interface ReservationClient {

    @GetMapping("/reservations/{id}/exists")
    ReservationDto exists(@PathVariable("id") Long id);

    @GetMapping("/reservations/{id}/contact")
    ReservationContactDto contact(@PathVariable("id") Long id);
}
