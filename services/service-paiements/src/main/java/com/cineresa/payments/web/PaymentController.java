package com.cineresa.payments.web;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cineresa.payments.dto.PaymentRequest;
import com.cineresa.payments.dto.PaymentResponse;
import com.cineresa.payments.service.PaymentService;
import com.cineresa.payments.service.IdempotencyService;

@RestController
@RequestMapping("/payments")
public class PaymentController {

    private final PaymentService paymentService;
    private final IdempotencyService idempotencyService;

    public PaymentController(PaymentService paymentService, IdempotencyService idempotencyService) {
        this.paymentService = paymentService;
        this.idempotencyService = idempotencyService;
    }

    @GetMapping
    public List<PaymentResponse> findAll(@RequestParam(required = false) Long reservationId) {
        return paymentService.findAll(reservationId);
    }

    @GetMapping("/{id}")
    public PaymentResponse findById(@PathVariable Long id) {
        return paymentService.findById(id);
    }

    @PostMapping
    public ResponseEntity<?> pay(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody PaymentRequest request) {
        var result = idempotencyService.execute(idempotencyKey, request, "/payments",
                PaymentResponse.class,
                payment -> URI.create("/payments/" + payment.id()),
                () -> paymentService.pay(request));
        var response = ResponseEntity.status(result.status());
        if (result.location() != null) {
            response.location(result.location());
        }
        return response.body(result.body() != null ? result.body() : result.errorBody());
    }

    @PostMapping("/{id}/refund")
    public PaymentResponse refund(@PathVariable Long id) {
        return paymentService.refund(id);
    }
}
