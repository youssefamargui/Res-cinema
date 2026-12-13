package com.cineresa.films.dto;

import com.cineresa.films.domain.Movie;

public record MovieResponse(
        Long id,
        String titre,
        int dureeMinutes,
        String genre,
        int ageMinimum,
        String synopsis
) {
    public static MovieResponse from(Movie movie) {
        return new MovieResponse(movie.getId(), movie.getTitre(), movie.getDureeMinutes(),
                movie.getGenre(), movie.getAgeMinimum(), movie.getSynopsis());
    }
}
