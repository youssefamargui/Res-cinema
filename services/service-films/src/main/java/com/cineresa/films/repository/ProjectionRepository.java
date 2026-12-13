package com.cineresa.films.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import com.cineresa.films.domain.Projection;
import com.cineresa.films.domain.StatutProjection;

public interface ProjectionRepository extends JpaRepository<Projection, Long> {

    List<Projection> findByFilmId(Long filmId);

    List<Projection> findByStatut(StatutProjection statut);

    List<Projection> findByDateHeureBetween(LocalDateTime debut, LocalDateTime fin);

    boolean existsByFilmId(Long filmId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Projection p where p.id = :id")
    java.util.Optional<Projection> findByIdForUpdate(@Param("id") Long id);
}
