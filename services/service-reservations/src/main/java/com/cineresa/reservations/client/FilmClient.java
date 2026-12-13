package com.cineresa.reservations.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import com.cineresa.reservations.client.dto.MovieDto;
import com.cineresa.reservations.client.dto.ProjectionDto;
import com.cineresa.reservations.client.dto.SeatChangeRequest;
import com.cineresa.reservations.client.dto.SeatStockDto;
import com.cineresa.reservations.remote.FeignConfig;

/**
 * Verification de la seance et reservation atomique des places aupres de service-films.
 */
@FeignClient(name = "service-films", configuration = FeignConfig.class)
public interface FilmClient {

    @GetMapping("/projections/{id}")
    ProjectionDto findProjection(@PathVariable("id") Long id);

    @GetMapping("/movies/{id}")
    MovieDto findMovie(@PathVariable("id") Long id);

    @PostMapping("/projections/{id}/seats/reserve")
    SeatStockDto reserveSeats(@PathVariable("id") Long id, @RequestBody SeatChangeRequest request);

    @PostMapping("/projections/{id}/seats/release")
    SeatStockDto releaseSeats(@PathVariable("id") Long id, @RequestBody SeatChangeRequest request);
}
