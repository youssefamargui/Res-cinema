package com.cineresa.films.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.cineresa.films.domain.Movie;

public interface MovieRepository extends JpaRepository<Movie, Long> {

    List<Movie> findByGenreIgnoreCase(String genre);

    List<Movie> findByTitreContainingIgnoreCase(String titre);
}
