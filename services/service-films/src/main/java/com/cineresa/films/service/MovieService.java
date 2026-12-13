package com.cineresa.films.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cineresa.films.domain.Movie;
import com.cineresa.films.dto.MovieRequest;
import com.cineresa.films.dto.MovieResponse;
import com.cineresa.films.exception.BusinessRuleException;
import com.cineresa.films.exception.ResourceNotFoundException;
import com.cineresa.films.repository.MovieRepository;
import com.cineresa.films.repository.ProjectionRepository;

/**
 * Couche service : règles de gestion, aucune logique dans le contrôleur.
 */
@Service
@Transactional(readOnly = true)
public class MovieService {

    private final MovieRepository movieRepository;
    private final ProjectionRepository projectionRepository;

    public MovieService(MovieRepository movieRepository, ProjectionRepository projectionRepository) {
        this.movieRepository = movieRepository;
        this.projectionRepository = projectionRepository;
    }

    public List<MovieResponse> findAll(String genre, String titre) {
        List<Movie> movies;
        if (genre != null && !genre.isBlank()) {
            movies = movieRepository.findByGenreIgnoreCase(genre);
        } else if (titre != null && !titre.isBlank()) {
            movies = movieRepository.findByTitreContainingIgnoreCase(titre);
        } else {
            movies = movieRepository.findAll();
        }
        return movies.stream().map(MovieResponse::from).toList();
    }

    public MovieResponse findById(Long id) {
        return MovieResponse.from(loadMovie(id));
    }

    @Transactional
    public MovieResponse create(MovieRequest request) {
        Movie movie = Movie.builder()
                .titre(request.titre().trim())
                .dureeMinutes(request.dureeMinutes())
                .genre(request.genre().trim())
                .ageMinimum(request.ageMinimum())
                .synopsis(request.synopsis())
                .build();
        return MovieResponse.from(movieRepository.save(movie));
    }

    @Transactional
    public MovieResponse update(Long id, MovieRequest request) {
        Movie movie = loadMovie(id);
        movie.setTitre(request.titre().trim());
        movie.setDureeMinutes(request.dureeMinutes());
        movie.setGenre(request.genre().trim());
        movie.setAgeMinimum(request.ageMinimum());
        movie.setSynopsis(request.synopsis());
        return MovieResponse.from(movieRepository.save(movie));
    }

    @Transactional
    public void delete(Long id) {
        Movie movie = loadMovie(id);
        // RG-10 : un film référencé par une séance ne peut pas être supprimé
        if (projectionRepository.existsByFilmId(id)) {
            throw new BusinessRuleException("RESOURCE_IN_USE",
                    "le film " + id + " est référencé par au moins une séance", 409);
        }
        movieRepository.delete(movie);
    }

    public Movie loadMovie(Long id) {
        return movieRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("MOVIE_NOT_FOUND",
                        "aucun film avec l'identifiant " + id));
    }
}
