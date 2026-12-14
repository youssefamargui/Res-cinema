package com.cineresa.reservations.web;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.cineresa.reservations.dto.ReservationDetailsResponse;
import com.cineresa.reservations.dto.ReservationContactResponse;
import com.cineresa.reservations.dto.ReservationRequest;
import com.cineresa.reservations.dto.ReservationResponse;
import com.cineresa.reservations.dto.ReservationUpdateRequest;
import com.cineresa.reservations.service.ReservationService;
import com.cineresa.reservations.service.IdempotencyService;

@RestController
@RequestMapping("/reservations")
public class ReservationController {

    private final ReservationService reservationService;
    private final IdempotencyService idempotencyService;

    public ReservationController(ReservationService reservationService, IdempotencyService idempotencyService) {
        this.reservationService = reservationService;
        this.idempotencyService = idempotencyService;
    }

    @GetMapping
    public List<ReservationResponse> findAll(@RequestParam(required = false) Long userId) {
        return reservationService.findAll(userId);
    }

    @GetMapping("/{id}")
    public ReservationResponse findById(@PathVariable Long id) {
        return reservationService.findById(id);
    }

    /** Endpoint de verification consomme par service-paiements (Feign). */
    @GetMapping("/{id}/exists")
    public ReservationResponse exists(@PathVariable Long id) {
        return reservationService.exists(id);
    }

    @GetMapping("/{id}/contact")
    public ReservationContactResponse contact(@PathVariable Long id) {
        return reservationService.contact(id);
    }

    /** Consultation enrichie : spectateur + film + seance + paiement (V4). */
    @GetMapping("/{id}/details")
    public ReservationDetailsResponse details(@PathVariable Long id) {
        return reservationService.details(id);
    }

    @PostMapping
    public ResponseEntity<?> create(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody ReservationRequest request) {
        var result = idempotencyService.execute(idempotencyKey, request, "/reservations",
                ReservationResponse.class,
                created -> URI.create("/reservations/" + created.id()),
                () -> reservationService.create(request));
        var response = ResponseEntity.status(result.status());
        if (result.location() != null) {
            response.location(result.location());
        }
        return response.body(result.body() != null ? result.body() : result.errorBody());
    }

    @PutMapping("/{id}")
    public ReservationResponse update(@PathVariable Long id,
                                      @Valid @RequestBody ReservationUpdateRequest request) {
        return reservationService.update(id, request);
    }

    @PatchMapping("/{id}/cancel")
    public ReservationResponse cancel(@PathVariable Long id) {
        return reservationService.cancel(id);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        reservationService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
