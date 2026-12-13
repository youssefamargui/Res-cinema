package com.cineresa.films.web;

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
import org.springframework.web.bind.annotation.RestController;

import com.cineresa.films.domain.StatutProjection;
import com.cineresa.films.dto.AvailabilityResponse;
import com.cineresa.films.dto.ProjectionRequest;
import com.cineresa.films.dto.ProjectionResponse;
import com.cineresa.films.dto.SeatChangeRequest;
import com.cineresa.films.service.ProjectionService;

@RestController
@RequestMapping("/projections")
public class ProjectionController {

    private final ProjectionService projectionService;

    public ProjectionController(ProjectionService projectionService) {
        this.projectionService = projectionService;
    }

    @GetMapping
    public List<ProjectionResponse> findAll(@RequestParam(required = false) Long filmId,
                                            @RequestParam(required = false) StatutProjection statut) {
        return projectionService.findAll(filmId, statut);
    }

    @GetMapping("/{id}")
    public ProjectionResponse findById(@PathVariable Long id) {
        return projectionService.findById(id);
    }

    @GetMapping("/{id}/availability")
    public AvailabilityResponse availability(@PathVariable Long id) {
        return projectionService.availability(id);
    }

    @PostMapping
    public ResponseEntity<ProjectionResponse> create(@Valid @RequestBody ProjectionRequest request) {
        ProjectionResponse created = projectionService.create(request);
        return ResponseEntity.created(URI.create("/projections/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    public ProjectionResponse update(@PathVariable Long id, @Valid @RequestBody ProjectionRequest request) {
        return projectionService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        projectionService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/cancel")
    public ProjectionResponse cancel(@PathVariable Long id) {
        return projectionService.cancel(id);
    }

    /** Opération interne (V4) : réservation atomique des places. */
    @PostMapping("/{id}/seats/reserve")
    public AvailabilityResponse reserveSeats(@PathVariable Long id,
                                             @Valid @RequestBody SeatChangeRequest request) {
        return projectionService.reserveSeats(id, request);
    }

    /** Opération interne (V4) : libération idempotente des places. */
    @PostMapping("/{id}/seats/release")
    public AvailabilityResponse releaseSeats(@PathVariable Long id,
                                             @Valid @RequestBody SeatChangeRequest request) {
        return projectionService.releaseSeats(id, request);
    }
}
