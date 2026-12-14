package com.cineresa.reservations.service;

import java.math.BigDecimal;
import java.time.Year;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.cineresa.reservations.client.FilmClient;
import com.cineresa.reservations.client.PaymentClient;
import com.cineresa.reservations.client.UserClient;
import com.cineresa.reservations.client.dto.MovieDto;
import com.cineresa.reservations.client.dto.PaymentDto;
import com.cineresa.reservations.client.dto.PaymentRequest;
import com.cineresa.reservations.client.dto.ProjectionDto;
import com.cineresa.reservations.client.dto.SeatChangeRequest;
import com.cineresa.reservations.client.dto.UserDto;
import com.cineresa.reservations.domain.Reservation;
import com.cineresa.reservations.domain.StatutReservation;
import com.cineresa.reservations.dto.ReservationDetailsResponse;
import com.cineresa.reservations.dto.ReservationContactResponse;
import com.cineresa.reservations.dto.ReservationRequest;
import com.cineresa.reservations.dto.ReservationResponse;
import com.cineresa.reservations.dto.ReservationUpdateRequest;
import com.cineresa.reservations.exception.BusinessRuleException;
import com.cineresa.reservations.exception.ResourceNotFoundException;
import com.cineresa.reservations.remote.RemoteServiceException;
import com.cineresa.reservations.remote.RemoteCallProtector;
import com.cineresa.reservations.repository.ReservationRepository;

/**
 * Coeur du jalon V4 : orchestration de la reservation.
 * <p>Sequence nominale : valider le spectateur (Feign) -> verifier la seance (Feign) ->
 * reserver les places (Feign, atomique) -> enregistrer la reservation -> encaisser (Feign) ->
 * confirmer et generer le QR code.
 * <p>Chaque echec declenche la compensation des places deja reservees : aucune reservation
 * partielle n'est laissee en base.
 * <p>La methode n'est volontairement pas transactionnelle : la reservation doit rester
 * enregistree (statut ANNULEE) lorsque le paiement est refuse.
 */
@Service
public class ReservationService {

    private static final Logger log = LoggerFactory.getLogger(ReservationService.class);
    private static final String STATUT_ENCAISSE = "ENCAISSE";

    private final ReservationRepository reservationRepository;
    private final UserClient userClient;
    private final FilmClient filmClient;
    private final PaymentClient paymentClient;
    private final ReservationOutboxService outboxService;
    private final RemoteCallProtector remoteCallProtector;

    public ReservationService(ReservationRepository reservationRepository,
                              UserClient userClient,
                              FilmClient filmClient,
                              PaymentClient paymentClient,
                              ReservationOutboxService outboxService,
                              RemoteCallProtector remoteCallProtector) {
        this.reservationRepository = reservationRepository;
        this.userClient = userClient;
        this.filmClient = filmClient;
        this.paymentClient = paymentClient;
        this.outboxService = outboxService;
        this.remoteCallProtector = remoteCallProtector;
    }

    public List<ReservationResponse> findAll(Long userId) {
        List<Reservation> reservations = userId == null
                ? reservationRepository.findAll()
                : reservationRepository.findByUserIdOrderByDateCreationDesc(userId);
        return reservations.stream().map(ReservationResponse::from).toList();
    }

    public ReservationResponse findById(Long id) {
        return ReservationResponse.from(load(id));
    }

    /**
     * Verification utilisee par service-paiements (Feign).
     */
    public ReservationResponse exists(Long id) {
        return findById(id);
    }

    public ReservationContactResponse contact(Long id) {
        Reservation reservation = load(id);
        String email = reservation.getUserEmail();
        if (email == null || email.isBlank()) {
            email = remoteCallProtector.executeRead("utilisateurs",
                    () -> userClient.findById(reservation.getUserId())).email();
        }
        return new ReservationContactResponse(reservation.getId(), reservation.getUserId(), email);
    }

    /**
     * Scenario nominal V4 avec compensations.
     */
    public ReservationResponse create(ReservationRequest request) {
        UserDto spectateur = remoteCallProtector.executeRead("utilisateurs",
                () -> userClient.findById(request.userId()));
        if (!spectateur.actif()) {
            throw new BusinessRuleException("USER_INACTIVE",
                    "le spectateur " + request.userId() + " est desactive", 403);
        }

        ProjectionDto seance = remoteCallProtector.executeRead("films",
                () -> filmClient.findProjection(request.projectionId()));
        if ("ANNULEE".equalsIgnoreCase(seance.statut())) {
            throw new BusinessRuleException("SCREENING_CANCELLED",
                    "la seance " + request.projectionId() + " est annulee", 409);
        }
        MovieDto film = remoteCallProtector.executeRead("films",
                () -> filmClient.findMovie(seance.filmId()));

        // RG-01 : le montant est calcule cote serveur, jamais fourni par le client
        BigDecimal montant = seance.tarifUnitaire()
                .multiply(BigDecimal.valueOf(request.nombrePlaces()));

        String reference = genererReference();

        // reservation atomique des places AVANT enregistrement (RG-02)
        remoteCallProtector.executeCommand("films", () -> filmClient.reserveSeats(request.projectionId(),
                new SeatChangeRequest(request.nombrePlaces(), reference, reference + ":reserve")));

        Reservation reservation;
        try {
            reservation = reservationRepository.save(Reservation.builder()
                    .reference(reference)
                    .userId(request.userId())
                    .userEmail(spectateur.email())
                    .userName(spectateur.nom())
                    .projectionId(request.projectionId())
                    .nombrePlaces(request.nombrePlaces())
                    .montant(montant)
                    .statut(StatutReservation.EN_ATTENTE_PAIEMENT)
                    .build());
        } catch (RuntimeException ex) {
            // impossible d'enregistrer : on rend immediatement les places
            try {
                libererPlaces(request.projectionId(), request.nombrePlaces(), reference,
                        reference + ":save-failure");
            } catch (RuntimeException compensationFailure) {
                ex.addSuppressed(compensationFailure);
                log.error("compensation impossible après l'échec d'enregistrement de {}: {}",
                        reference, compensationFailure.getMessage());
            }
            throw ex;
        }

        try {
            String paymentKey = UUID.nameUUIDFromBytes(
                    (reservation.getReference() + ":payment").getBytes(StandardCharsets.UTF_8)).toString();
            PaymentDto paiement = remoteCallProtector.executeRead("paiements",
                    () -> paymentClient.pay(paymentKey,
                            new PaymentRequest(reservation.getId(), montant, request.moyen().name())));

            if (!STATUT_ENCAISSE.equals(paiement.statut())) {
                annuler(reservation, "paiement refuse (" + paiement.statut() + ")",
                        reservation.getReference() + ":payment-rejected");
                throw new BusinessRuleException("PAYMENT_FAILED",
                        "le paiement a ete refuse, la reservation est annulee et les places liberees", 409);
            }

            reservation.setPaymentId(paiement.id());
            try {
                confirmer(reservation, seance, film);
            } catch (RuntimeException confirmationFailure) {
                RemoteServiceException compensationError = new RemoteServiceException(
                        503, "CONFIRMATION_FAILED",
                        "la confirmation a échoué après l'encaissement, compensation lancée");
                compensationError.addSuppressed(confirmationFailure);
                try {
                    PaymentDto remboursement = remoteCallProtector.executeRead("paiements",
                            () -> paymentClient.refund(paiement.id()));
                    if (!"REMBOURSE".equals(remboursement.statut())) {
                        throw new IllegalStateException("le remboursement n'a pas été confirmé");
                    }
                } catch (RuntimeException refundFailure) {
                    compensationError.addSuppressed(refundFailure);
                    throw compensationError;
                }

                try {
                    libererPlaces(reservation.getProjectionId(), reservation.getNombrePlaces(),
                            reservation.getReference(), reservation.getReference() + ":confirmation-failure");
                } catch (RuntimeException releaseFailure) {
                    compensationError.addSuppressed(releaseFailure);
                    log.error("libération des places impossible après remboursement de {}: {}",
                            reservation.getReference(), releaseFailure.getMessage());
                }
                reservation.changerStatut(StatutReservation.REMBOURSEE);
                try {
                    outboxService.saveWithEvent(reservation, "reservation.cancelled", "reservation.cancelled",
                            cancellationEvent(reservation, "CONFIRMATION_FAILED"));
                } catch (RuntimeException persistenceFailure) {
                    compensationError.addSuppressed(persistenceFailure);
                }
                throw compensationError;
            }
            log.info("reservation {} confirmee ({} places, {} EUR)",
                    reservation.getReference(), reservation.getNombrePlaces(), montant);
            return ReservationResponse.from(reservation);

        } catch (RemoteServiceException ex) {
            if ("CONFIRMATION_FAILED".equals(ex.getCode())) {
                throw ex;
            }
            // paiement indisponible ou en erreur : compensation puis remontee de l'erreur
            try {
                annuler(reservation, "service de paiement indisponible : " + ex.getMessage(),
                        reservation.getReference() + ":payment-unavailable");
            } catch (RuntimeException compensationFailure) {
                ex.addSuppressed(compensationFailure);
                log.error("compensation impossible pour {}: {}",
                        reservation.getReference(), compensationFailure.getMessage());
            }
            throw ex;
        }
    }

    /**
     * Modification du nombre de places, uniquement avant paiement.
     * Les places sont ajustees aupres de service-films par le delta.
     */
    public ReservationResponse update(Long id, ReservationUpdateRequest request) {
        Reservation reservation = load(id);
        if (reservation.getStatut() != StatutReservation.EN_ATTENTE_PAIEMENT) {
            throw new BusinessRuleException("INVALID_STATUS_TRANSITION",
                    "seule une reservation en attente de paiement peut etre modifiee", 409);
        }
        int delta = request.nombrePlaces() - reservation.getNombrePlaces();
        String operationId = reservation.getReference() + ":update:" + UUID.randomUUID();
        ProjectionDto seance = remoteCallProtector.executeRead("films",
                () -> filmClient.findProjection(reservation.getProjectionId()));

        if (delta > 0) {
            remoteCallProtector.executeCommand("films", () -> filmClient.reserveSeats(reservation.getProjectionId(),
                    new SeatChangeRequest(delta, reservation.getReference(), operationId + ":reserve")));
        } else if (delta < 0) {
            remoteCallProtector.executeCommand("films", () -> filmClient.releaseSeats(reservation.getProjectionId(),
                    new SeatChangeRequest(-delta, reservation.getReference(), operationId + ":release")));
        }

        reservation.setNombrePlaces(request.nombrePlaces());
        reservation.setMontant(seance.tarifUnitaire().multiply(BigDecimal.valueOf(request.nombrePlaces())));
        return ReservationResponse.from(reservationRepository.save(reservation));
    }

    /**
     * Annulation d'une reservation confirmee : remboursement (si paiement encaisse)
     * puis restitution des places.
     */
    public ReservationResponse cancel(Long id) {
        Reservation reservation = load(id);
        if (reservation.getStatut() != StatutReservation.CONFIRMEE) {
            throw new BusinessRuleException("INVALID_STATUS_TRANSITION",
                    "seule une reservation CONFIRMEE peut etre annulee (statut actuel : "
                            + reservation.getStatut() + ")", 409);
        }

        if (reservation.getPaymentId() != null) {
            remoteCallProtector.executeRead("paiements",
                    () -> paymentClient.refund(reservation.getPaymentId()));
        }
        libererPlaces(reservation.getProjectionId(), reservation.getNombrePlaces(), reservation.getReference(),
                reservation.getReference() + ":cancel");

        reservation.changerStatut(reservation.getPaymentId() == null
                ? StatutReservation.ANNULEE
                : StatutReservation.REMBOURSEE);
        outboxService.saveWithEvent(reservation, "reservation.cancelled", "reservation.cancelled",
                cancellationEvent(reservation, "USER_CANCELLED"));
        log.info("reservation {} annulee -> {}", reservation.getReference(), reservation.getStatut());
        return ReservationResponse.from(reservation);
    }

    /**
     * Suppression autorisee uniquement pour une reservation deja annulee (aucun fait comptable).
     */
    public void delete(Long id) {
        Reservation reservation = load(id);
        if (reservation.getStatut() != StatutReservation.ANNULEE) {
            throw new BusinessRuleException("INVALID_STATUS_TRANSITION",
                    "seule une reservation ANNULEE peut etre supprimee", 409);
        }
        reservationRepository.delete(reservation);
    }

    /**
     * Consultation ENRICHIE (exigence V4) : reservation + spectateur + film + seance + paiement.
     */
    public ReservationDetailsResponse details(Long id) {
        Reservation r = load(id);
        UserDto spectateur = remoteCallProtector.executeRead("utilisateurs",
                () -> userClient.findById(r.getUserId()));
        ProjectionDto seance = remoteCallProtector.executeRead("films",
                () -> filmClient.findProjection(r.getProjectionId()));
        MovieDto film = remoteCallProtector.executeRead("films",
                () -> filmClient.findMovie(seance.filmId()));
        PaymentDto paiement = r.getPaymentId() == null ? null
                : remoteCallProtector.executeRead("paiements", () -> paymentClient.findById(r.getPaymentId()));

        return new ReservationDetailsResponse(r.getId(), r.getReference(), r.getStatut(),
                r.getNombrePlaces(), r.getMontant(), r.getCodeQR(), r.getDateCreation(),
                spectateur, film, seance, paiement);
    }

    // ------------------------------------------------------------------ interne

    private void confirmer(Reservation reservation, ProjectionDto projection, MovieDto film) {
        reservation.setCodeQR("QR-" + UUID.randomUUID().toString().toUpperCase(Locale.ROOT));
        reservation.changerStatut(StatutReservation.CONFIRMEE);
        outboxService.saveWithEvent(reservation, "reservation.confirmed", "reservation.confirmed",
                Map.of("reservationId", reservation.getId(),
                        "userId", reservation.getUserId(),
                        "email", reservation.getUserEmail(),
                        "nomSpectateur", reservation.getUserName(),
                        "filmTitre", film.titre(),
                        "nomSalle", projection.nomSalle(),
                        "dateHeure", projection.dateHeure(),
                        "nombrePlaces", reservation.getNombrePlaces(),
                        "montant", reservation.getMontant(),
                        "codeQR", reservation.getCodeQR()));
    }

    /**
     * Compensation : libere les places puis marque la reservation ANNULEE.
     * L'echec de la compensation est journalise sans masquer l'erreur d'origine.
     */
    private void annuler(Reservation reservation, String motif, String operationId) {
        libererPlaces(reservation.getProjectionId(), reservation.getNombrePlaces(), reservation.getReference(),
                operationId);
        reservation.changerStatut(StatutReservation.ANNULEE);
        outboxService.saveWithEvent(reservation, "reservation.cancelled", "reservation.cancelled",
                cancellationEvent(reservation, motif));
        log.warn("reservation {} annulee : {}", reservation.getReference(), motif);
    }

    private Map<String, Object> cancellationEvent(Reservation reservation, String motif) {
        String email = reservation.getUserEmail();
        if (email == null || email.isBlank()) {
            email = remoteCallProtector.executeRead("utilisateurs",
                    () -> userClient.findById(reservation.getUserId())).email();
        }
        return Map.of("reservationId", reservation.getId(),
                "userId", reservation.getUserId(),
                "email", email,
                "motif", motif,
                "montantRembourse", reservation.getPaymentId() == null
                        ? BigDecimal.ZERO : reservation.getMontant());
    }

    private void libererPlaces(Long projectionId, int nombrePlaces, String reference, String operationId) {
        remoteCallProtector.executeCommand("films", () -> filmClient.releaseSeats(projectionId,
                new SeatChangeRequest(nombrePlaces, reference, operationId)));
    }

    /**
     * Reference lisible CR-AAAA-NNNNNN, unique. En cas de collision concurrente,
     * la contrainte unique est retentee quelques fois.
     */
    private String genererReference() {
        String prefixe = "CR-" + Year.now().getValue() + "-";
        for (int tentative = 0; tentative < 5; tentative++) {
            long suivant = reservationRepository.countByReferenceStartingWith(prefixe) + 1 + tentative;
            String candidate = prefixe + String.format("%06d", suivant);
            if (reservationRepository.findByReference(candidate).isEmpty()) {
                return candidate;
            }
        }
        throw new BusinessRuleException("REFERENCE_CONFLICT",
                "impossible de generer une reference unique, reessayez", 409);
    }

    private Reservation load(Long id) {
        return reservationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("RESERVATION_NOT_FOUND",
                        "aucune reservation avec l'identifiant " + id));
    }
}
