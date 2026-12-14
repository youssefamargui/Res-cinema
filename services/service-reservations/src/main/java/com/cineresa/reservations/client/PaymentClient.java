package com.cineresa.reservations.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

import com.cineresa.reservations.client.dto.PaymentDto;
import com.cineresa.reservations.client.dto.PaymentRequest;
import com.cineresa.reservations.remote.FeignConfig;

/**
 * Encaissement et remboursement aupres de service-paiements.
 */
@FeignClient(name = "service-paiements", configuration = FeignConfig.class)
public interface PaymentClient {

    @PostMapping("/payments")
    PaymentDto pay(@RequestHeader("Idempotency-Key") String idempotencyKey,
                   @RequestBody PaymentRequest request);

    @PostMapping("/payments/{id}/refund")
    PaymentDto refund(@PathVariable("id") Long id);

    @GetMapping("/payments/{id}")
    PaymentDto findById(@PathVariable("id") Long id);
}
