package com.cineresa.films.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.cineresa.films.domain.Projection;
import com.cineresa.films.domain.StatutProjection;

public interface ProjectionRepository extends JpaRepository<Projection, Long> {

    List<Projection> findByFilmId(Long filmId);

    List<Projection> findByStatut(StatutProjection statut);

    List<Projection> findByDateHeureBetween(LocalDateTime debut, LocalDateTime fin);

    boolean existsByFilmId(Long filmId);

    /**
     * Réservation ATOMIQUE de places : la condition est évaluée par la base,
     * ce qui évite toute surréservation en cas d'appels concurrents.
     * Retourne 0 si les places ne sont pas disponibles (ou séance annulée).
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Projection p set p.placesRestantes = p.placesRestantes - :places "
            + "where p.id = :id and p.statut = :statut and p.placesRestantes >= :places")
    int reserveSeats(@Param("id") Long id,
                     @Param("places") int places,
                     @Param("statut") StatutProjection statut);

    /**
     * Libération IDEMPOTENTE : plafonnée à placesTotales (RG-08).
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Projection p set p.placesRestantes = "
            + "case when p.placesRestantes + :places > p.placesTotales "
            + "then p.placesTotales else p.placesRestantes + :places end "
            + "where p.id = :id")
    int releaseSeats(@Param("id") Long id, @Param("places") int places);
}
