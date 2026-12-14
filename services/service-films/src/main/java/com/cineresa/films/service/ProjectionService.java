package com.cineresa.films.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cineresa.films.domain.Projection;
import com.cineresa.films.domain.SeatOperation;
import com.cineresa.films.domain.StatutProjection;
import com.cineresa.films.dto.AvailabilityResponse;
import com.cineresa.films.dto.ProjectionRequest;
import com.cineresa.films.dto.ProjectionResponse;
import com.cineresa.films.dto.SeatChangeRequest;
import com.cineresa.films.exception.BusinessRuleException;
import com.cineresa.films.exception.ResourceNotFoundException;
import com.cineresa.films.repository.MovieRepository;
import com.cineresa.films.repository.ProjectionRepository;
import com.cineresa.films.repository.SeatOperationRepository;

@Service
@Transactional(readOnly = true)
public class ProjectionService {

    private final ProjectionRepository projectionRepository;
    private final MovieRepository movieRepository;
    private final SeatOperationRepository seatOperationRepository;

    public ProjectionService(ProjectionRepository projectionRepository,
                             MovieRepository movieRepository,
                             SeatOperationRepository seatOperationRepository) {
        this.projectionRepository = projectionRepository;
        this.movieRepository = movieRepository;
        this.seatOperationRepository = seatOperationRepository;
    }

    public List<ProjectionResponse> findAll(Long filmId, StatutProjection statut) {
        List<Projection> projections;
        if (filmId != null) {
            projections = projectionRepository.findByFilmId(filmId);
        } else if (statut != null) {
            projections = projectionRepository.findByStatut(statut);
        } else {
            projections = projectionRepository.findAll();
        }
        return projections.stream().map(ProjectionResponse::from).toList();
    }

    public ProjectionResponse findById(Long id) {
        return ProjectionResponse.from(loadProjection(id));
    }

    public AvailabilityResponse availability(Long id) {
        return AvailabilityResponse.from(loadProjection(id));
    }

    @Transactional
    public ProjectionResponse create(ProjectionRequest request) {
        // validation de la référence LOCALE (même base, mais contrôle explicite)
        if (!movieRepository.existsById(request.filmId())) {
            throw new ResourceNotFoundException("MOVIE_NOT_FOUND",
                    "aucun film avec l'identifiant " + request.filmId());
        }
        Projection projection = Projection.builder()
                .filmId(request.filmId())
                .nomSalle(request.nomSalle().trim())
                .dateHeure(request.dateHeure())
                .tarifUnitaire(request.tarifUnitaire())
                .placesTotales(request.placesTotales())
                .placesRestantes(request.placesTotales())
                .statut(StatutProjection.PROGRAMMEE)
                .build();
        return ProjectionResponse.from(projectionRepository.save(projection));
    }

    @Transactional
    public ProjectionResponse update(Long id, ProjectionRequest request) {
        Projection projection = loadProjection(id);
        if (projection.getStatut() == StatutProjection.ANNULEE) {
            throw new BusinessRuleException("SCREENING_CANCELLED",
                    "une séance annulée ne peut plus être reprogrammée (RG-11)", 409);
        }
        if (!movieRepository.existsById(request.filmId())) {
            throw new ResourceNotFoundException("MOVIE_NOT_FOUND",
                    "aucun film avec l'identifiant " + request.filmId());
        }
        int placesReservees = projection.getPlacesTotales() - projection.getPlacesRestantes();
        if (request.placesTotales() < placesReservees) {
            throw new BusinessRuleException("INVALID_CAPACITY",
                    "impossible de réduire sous les " + placesReservees + " places déjà réservées", 409);
        }
        projection.setFilmId(request.filmId());
        projection.setNomSalle(request.nomSalle().trim());
        projection.setDateHeure(request.dateHeure());
        projection.setTarifUnitaire(request.tarifUnitaire());
        projection.setPlacesTotales(request.placesTotales());
        projection.setPlacesRestantes(request.placesTotales() - placesReservees);
        return ProjectionResponse.from(projectionRepository.save(projection));
    }

    @Transactional
    public void delete(Long id) {
        Projection projection = loadProjection(id);
        // RG-08 / V1 : suppression seulement si aucune place n'est réservée
        if (projection.getPlacesRestantes() != projection.getPlacesTotales()) {
            throw new BusinessRuleException("RESOURCE_IN_USE",
                    "des places sont déjà réservées sur cette séance", 409);
        }
        projectionRepository.delete(projection);
    }

    @Transactional
    public ProjectionResponse cancel(Long id) {
        Projection projection = loadProjection(id);
        if (projection.getStatut() == StatutProjection.ANNULEE) {
            throw new BusinessRuleException("INVALID_STATUS_TRANSITION", "séance déjà annulée", 409);
        }
        projection.setStatut(StatutProjection.ANNULEE);
        return ProjectionResponse.from(projectionRepository.save(projection));
    }

    /**
     * Réservation atomique des places — appelée par service-reservations (V4).
     */
    @Transactional
    public AvailabilityResponse reserveSeats(Long id, SeatChangeRequest request) {
        return applySeatChange(id, request, "RESERVE");
    }

    @Transactional
    public AvailabilityResponse releaseSeats(Long id, SeatChangeRequest request) {
        return applySeatChange(id, request, "RELEASE");
    }

    private AvailabilityResponse applySeatChange(Long id, SeatChangeRequest request, String operationType) {
        Projection projection = projectionRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("PROJECTION_NOT_FOUND",
                        "aucune séance avec l'identifiant " + id));
        String operationId = request.effectiveOperationId(operationType);
        SeatOperation previous = seatOperationRepository.findByProjectionIdAndOperationId(id, operationId)
                .orElse(null);
        if (previous != null) {
            if (!previous.getOperationType().equals(operationType)
                    || previous.getSeatCount() != request.nombrePlaces()
                    || !previous.getReservationReference().equals(request.reference())) {
                throw new BusinessRuleException("IDEMPOTENCY_KEY_REUSED",
                        "l'identifiant d'opération a déjà été utilisé avec une autre requête", 409);
            }
            return AvailabilityResponse.from(projection);
        }

        if ("RESERVE".equals(operationType)) {
            reserveSeats(projection, request.nombrePlaces());
        } else {
            releaseSeats(projection, request.nombrePlaces());
        }
        projectionRepository.save(projection);
        seatOperationRepository.save(SeatOperation.builder()
                .projectionId(id)
                .operationId(operationId)
                .reservationReference(request.reference())
                .operationType(operationType)
                .seatCount(request.nombrePlaces())
                .build());
        return AvailabilityResponse.from(projection);
    }

    private void reserveSeats(Projection projection, int numberOfSeats) {
        if (projection.getStatut() == StatutProjection.ANNULEE) {
            throw new BusinessRuleException("SCREENING_CANCELLED", "la séance est annulée", 409);
        }
        if (projection.getPlacesRestantes() < numberOfSeats) {
            throw new BusinessRuleException("SEATS_UNAVAILABLE",
                    "places insuffisantes : demandé " + numberOfSeats
                            + ", disponible " + projection.getPlacesRestantes(), 409);
        }
        projection.setPlacesRestantes(projection.getPlacesRestantes() - numberOfSeats);
    }

    private void releaseSeats(Projection projection, int numberOfSeats) {
        int seatsReserved = projection.getPlacesTotales() - projection.getPlacesRestantes();
        if (numberOfSeats > seatsReserved) {
            throw new BusinessRuleException("SEAT_RELEASE_EXCEEDS_RESERVED",
                    "impossible de libérer " + numberOfSeats + " places alors que " + seatsReserved
                            + " sont réservées", 409);
        }
        projection.setPlacesRestantes(projection.getPlacesRestantes() + numberOfSeats);
    }

    private Projection loadProjection(Long id) {
        return projectionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("PROJECTION_NOT_FOUND",
                        "aucune séance avec l'identifiant " + id));
    }
}
