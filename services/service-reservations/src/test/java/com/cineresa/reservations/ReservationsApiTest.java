package com.cineresa.reservations;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;

import com.cineresa.reservations.client.FilmClient;
import com.cineresa.reservations.client.PaymentClient;
import com.cineresa.reservations.client.UserClient;
import com.cineresa.reservations.client.dto.MovieDto;
import com.cineresa.reservations.client.dto.PaymentDto;
import com.cineresa.reservations.client.dto.ProjectionDto;
import com.cineresa.reservations.client.dto.SeatStockDto;
import com.cineresa.reservations.client.dto.UserDto;
import com.cineresa.reservations.domain.Reservation;
import com.cineresa.reservations.domain.StatutReservation;
import com.cineresa.reservations.remote.RemoteServiceException;
import com.cineresa.reservations.remote.RemoteCallProtector;
import com.cineresa.reservations.repository.OutboxEventRepository;
import com.cineresa.reservations.repository.IdempotencyRecordRepository;
import com.cineresa.reservations.repository.ReservationRepository;

/**
 * Tests d'intégration du jalon V4 : orchestration OpenFeign, calcul du montant,
 * compensations et consultation enrichie. Les services distants sont simulés.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReservationsApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @Autowired
    private RemoteCallProtector remoteCallProtector;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @MockBean
    private UserClient userClient;

    @MockBean
    private FilmClient filmClient;

    @MockBean
    private PaymentClient paymentClient;

    @BeforeEach
    void setUp() {
        reservationRepository.deleteAll();
        outboxEventRepository.deleteAll();
        idempotencyRecordRepository.deleteAll();
        circuitBreakerRegistry.getAllCircuitBreakers().forEach(
                io.github.resilience4j.circuitbreaker.CircuitBreaker::reset);
        when(userClient.findById(1L)).thenReturn(new UserDto(1L, "Amal Benali", "amal@example.com", "SPECTATEUR", true));
        when(filmClient.findProjection(10L)).thenReturn(new ProjectionDto(10L, 5L, "Salle 3",
                LocalDateTime.now().plusDays(3), new BigDecimal("12.00"), 120, 120, "PROGRAMMEE"));
        when(filmClient.findMovie(5L)).thenReturn(new MovieDto(5L, "Dune", 166, "Science-fiction", 12));
        when(filmClient.reserveSeats(eq(10L), any())).thenReturn(new SeatStockDto(10L, 120, 118, "PROGRAMMEE"));
        when(filmClient.releaseSeats(eq(10L), any())).thenReturn(new SeatStockDto(10L, 120, 120, "PROGRAMMEE"));
        when(paymentClient.pay(any(String.class), any())).thenReturn(new PaymentDto(77L, 1L, new BigDecimal("24.00"),
                "CARTE", "ENCAISSE", "PAY-TEST"));
        when(paymentClient.refund(77L)).thenReturn(new PaymentDto(77L, 1L, new BigDecimal("24.00"),
                "CARTE", "REMBOURSE", "PAY-TEST"));
        when(paymentClient.findById(77L)).thenReturn(new PaymentDto(77L, 1L, new BigDecimal("24.00"),
                "CARTE", "ENCAISSE", "PAY-TEST"));
    }

    @Test
    void creationNominaleConfirmeLaReservationEtGenereLeQrCode() throws Exception {
        mockMvc.perform(post("/reservations").header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps(1L, 10L, 2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("CONFIRMEE"))
                .andExpect(jsonPath("$.montant").value(24.00))
                .andExpect(jsonPath("$.codeQR").isNotEmpty())
                .andExpect(jsonPath("$.reference").value(org.hamcrest.Matchers.startsWith("CR-")));

        verify(filmClient).reserveSeats(eq(10L), any());
        verify(paymentClient).pay(any(String.class), any());
        org.junit.jupiter.api.Assertions.assertEquals(1, outboxEventRepository.count());
        var outboxEvent = outboxEventRepository.findAll().get(0);
        org.junit.jupiter.api.Assertions.assertEquals("reservation.confirmed", outboxEvent.getEventType());
        org.junit.jupiter.api.Assertions.assertTrue(outboxEvent.getPayload().contains("QR-"));
    }

    @Test
    void placesInsuffisantesRenvoie409SansEnregistrerDeReservation() throws Exception {
        when(filmClient.reserveSeats(eq(10L), any()))
                .thenThrow(new RemoteServiceException(409, "SEATS_UNAVAILABLE", "places insuffisantes"));
        String key = UUID.randomUUID().toString();
        String body = corps(1L, 10L, 2);

        mockMvc.perform(post("/reservations").header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SEATS_UNAVAILABLE"));
        mockMvc.perform(post("/reservations").header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SEATS_UNAVAILABLE"));

        org.junit.jupiter.api.Assertions.assertEquals(0, reservationRepository.count());
        verify(paymentClient, never()).pay(any(String.class), any());
        verify(filmClient, org.mockito.Mockito.times(1)).reserveSeats(eq(10L), any());
    }

    @Test
    void paiementRefuseCompenseEnLiberantLesPlaces() throws Exception {
        when(paymentClient.pay(any(String.class), any())).thenReturn(new PaymentDto(78L, 1L, new BigDecimal("24.00"),
                "CARTE", "ECHOUE", "PAY-TEST"));

        mockMvc.perform(post("/reservations").header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps(1L, 10L, 2)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_FAILED"));

        Reservation enregistree = reservationRepository.findAll().get(0);
        org.junit.jupiter.api.Assertions.assertEquals(StatutReservation.ANNULEE, enregistree.getStatut());
        verify(filmClient).releaseSeats(eq(10L), any());
    }

    @Test
    void serviceDistantIndisponibleCompensePuisRenvoie503() throws Exception {
        when(paymentClient.pay(any(String.class), any()))
                .thenThrow(new RemoteServiceException(503, "DEPENDENCY_UNAVAILABLE", "paiement indisponible"));

        mockMvc.perform(post("/reservations").header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps(1L, 10L, 2)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("DEPENDENCY_UNAVAILABLE"));

        org.junit.jupiter.api.Assertions.assertEquals(StatutReservation.ANNULEE,
                reservationRepository.findAll().get(0).getStatut());
        verify(filmClient).releaseSeats(eq(10L), any());
    }

    @Test
    void serviceFilmsIndisponibleRenvoie503SansReservationPartielle() throws Exception {
        when(filmClient.findProjection(10L))
                .thenThrow(new RemoteServiceException(503, "DEPENDENCY_UNAVAILABLE", "films indisponible"));

        mockMvc.perform(post("/reservations").header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content(corps(1L, 10L, 2)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("DEPENDENCY_UNAVAILABLE"));

        org.junit.jupiter.api.Assertions.assertEquals(0, reservationRepository.count());
        verify(filmClient, never()).reserveSeats(eq(10L), any());
        verify(paymentClient, never()).pay(any(String.class), any());
    }

    @Test
    void rejeuMemeCleEtMemeCorpsRetourneLaMemeReservationSansNouvelAppelDistant() throws Exception {
        String key = UUID.randomUUID().toString();
        String body = corps(1L, 10L, 2);

        var first = mockMvc.perform(post("/reservations").header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        var replay = mockMvc.perform(post("/reservations").header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();

        org.junit.jupiter.api.Assertions.assertEquals(
                new com.fasterxml.jackson.databind.ObjectMapper().readTree(first.getResponse().getContentAsString())
                        .get("id").asLong(),
                new com.fasterxml.jackson.databind.ObjectMapper().readTree(replay.getResponse().getContentAsString())
                        .get("id").asLong());
        org.junit.jupiter.api.Assertions.assertEquals(1, reservationRepository.count());
        verify(paymentClient, org.mockito.Mockito.times(1)).pay(any(String.class), any());
    }

    @Test
    void cleIdempotenceReutiliseeAvecUnCorpsDifferentRenvoie409() throws Exception {
        String key = UUID.randomUUID().toString();
        mockMvc.perform(post("/reservations").header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(corps(1L, 10L, 2)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/reservations").header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(corps(1L, 10L, 3)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));

        org.junit.jupiter.api.Assertions.assertEquals(1, reservationRepository.count());
    }

    @Test
    void creationSansCleIdempotenceRenvoieErreurNormalisee() throws Exception {
        mockMvc.perform(post("/reservations").contentType(MediaType.APPLICATION_JSON)
                        .content(corps(1L, 10L, 2)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_IDEMPOTENCY_KEY"));
    }

    @Test
    void retryConfigurePuisOuvertureDuCircuitEtReponseDegradee() {
        var circuitBreaker = circuitBreakerRegistry.circuitBreaker("films");
        circuitBreaker.reset();
        try {
            AtomicInteger attempts = new AtomicInteger();
            org.junit.jupiter.api.Assertions.assertThrows(RemoteServiceException.class,
                    () -> remoteCallProtector.executeRead("films", () -> {
                        attempts.incrementAndGet();
                        throw new RemoteServiceException(503, "DEPENDENCY_UNAVAILABLE", "films indisponible");
                    }));

            org.junit.jupiter.api.Assertions.assertEquals(3, attempts.get());
            org.junit.jupiter.api.Assertions.assertEquals(
                    io.github.resilience4j.circuitbreaker.CircuitBreaker.State.OPEN, circuitBreaker.getState());
            RemoteServiceException fallback = org.junit.jupiter.api.Assertions.assertThrows(
                    RemoteServiceException.class,
                    () -> remoteCallProtector.executeRead("films", () -> "unreachable"));
            org.junit.jupiter.api.Assertions.assertEquals(503, fallback.getStatus());
        } finally {
            circuitBreaker.reset();
        }
    }

    @Test
    void annulationRemboursePuisRendLesPlaces() throws Exception {
        Long id = reservationConfirmee();

        mockMvc.perform(patch("/reservations/{id}/cancel", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("REMBOURSEE"));

        verify(paymentClient).refund(77L);
        verify(filmClient).releaseSeats(eq(10L), any());
        org.junit.jupiter.api.Assertions.assertEquals(1, outboxEventRepository.count());
    }

    @Test
    void annulationRefuseeSiLaReservationNestPasConfirmee() throws Exception {
        Reservation r = reservationRepository.save(Reservation.builder()
                .reference("CR-2099-000001").userId(1L).projectionId(10L).nombrePlaces(2)
                .montant(new BigDecimal("24.00")).statut(StatutReservation.EN_ATTENTE_PAIEMENT).build());

        mockMvc.perform(patch("/reservations/{id}/cancel", r.getId()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
    }

    @Test
    void consultationEnrichieAgregeLesQuatreServices() throws Exception {
        Long id = reservationConfirmee();

        mockMvc.perform(get("/reservations/{id}/details", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.spectateur.email").value("amal@example.com"))
                .andExpect(jsonPath("$.film.titre").value("Dune"))
                .andExpect(jsonPath("$.seance.nomSalle").value("Salle 3"))
                .andExpect(jsonPath("$.paiement.statut").value("ENCAISSE"));
    }

    @Test
    void reservationInexistanteRenvoie404() throws Exception {
        mockMvc.perform(get("/reservations/{id}", 999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_FOUND"));
    }

    private Long reservationConfirmee() {
        Reservation r = reservationRepository.save(Reservation.builder()
                .reference("CR-2099-000002").userId(1L).projectionId(10L).nombrePlaces(2)
                .montant(new BigDecimal("24.00")).codeQR("QR-TEST")
                .paymentId(77L).statut(StatutReservation.CONFIRMEE).build());
        return r.getId();
    }

    private String corps(Long userId, Long projectionId, int places) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("userId", userId);
        body.put("projectionId", projectionId);
        body.put("nombrePlaces", places);
        body.put("moyen", "CARTE");
        return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(body);
    }
}
