package com.cineresa.payments;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.cineresa.payments.client.ReservationClient;
import com.cineresa.payments.client.dto.ReservationContactDto;
import com.cineresa.payments.client.dto.ReservationDto;
import com.cineresa.payments.repository.OutboxEventRepository;
import com.cineresa.payments.repository.PaymentRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Tests d'intégration du jalon V4 (service-paiements) : vérification Feign de la réservation,
 * cohérence du montant, encaissement simulé, remboursement unique.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PaymentsApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ReservationClient reservationClient;

    @BeforeEach
    void setUp() {
        paymentRepository.deleteAll();
        outboxEventRepository.deleteAll();
        when(reservationClient.exists(1L)).thenReturn(new ReservationDto(1L, "CR-2026-000001", 1L, 10L,
                2, new BigDecimal("24.00"), null, null, "EN_ATTENTE_PAIEMENT"));
        when(reservationClient.contact(1L))
                .thenReturn(new ReservationContactDto(1L, 1L, "amal@example.com"));
    }

    @Test
    void encaissementNominal() throws Exception {
        mockMvc.perform(post("/payments").contentType(MediaType.APPLICATION_JSON)
                        .content(corps(1L, "24.00", "CARTE")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("ENCAISSE"))
                .andExpect(jsonPath("$.referenceExterne").isNotEmpty());
    }

    @Test
    void montantIncoherentRefuse() throws Exception {
        mockMvc.perform(post("/payments").contentType(MediaType.APPLICATION_JSON)
                        .content(corps(1L, "30.00", "CARTE")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MONTANT_INCOHERENT"));
    }

    @Test
    void reservationDejaPayeeRefusee() throws Exception {
        when(reservationClient.exists(1L)).thenReturn(new ReservationDto(1L, "CR-2026-000001", 1L, 10L,
                2, new BigDecimal("24.00"), "QR-TEST", 77L, "CONFIRMEE"));

        mockMvc.perform(post("/payments").contentType(MediaType.APPLICATION_JSON)
                        .content(corps(1L, "24.00", "CARTE")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_PAYABLE"));
    }

    @Test
    void montantAuDelaDuPlafondDonneUnPaiementEchoue() throws Exception {
        when(reservationClient.exists(1L)).thenReturn(new ReservationDto(1L, "CR-2026-000001", 1L, 10L,
                10, new BigDecimal("120.00"), null, null, "EN_ATTENTE_PAIEMENT"));

        mockMvc.perform(post("/payments").contentType(MediaType.APPLICATION_JSON)
                        .content(corps(1L, "120.00", "CARTE")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("ECHOUE"));
    }

    @Test
    void remboursementPuisSecondRemboursementRefuse() throws Exception {
        MvcResult creation = mockMvc.perform(post("/payments").contentType(MediaType.APPLICATION_JSON)
                        .content(corps(1L, "24.00", "CARTE")))
                .andExpect(status().isCreated())
                .andReturn();
        long paymentId = objectMapper.readTree(creation.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/payments/{id}/refund", paymentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("REMBOURSE"));
        org.junit.jupiter.api.Assertions.assertEquals(1, outboxEventRepository.count());

        mockMvc.perform(post("/payments/{id}/refund", paymentId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REFUND_NOT_ALLOWED"));
        org.junit.jupiter.api.Assertions.assertEquals(1, outboxEventRepository.count());
    }

    @Test
    void paiementInexistantRenvoie404() throws Exception {
        mockMvc.perform(get("/payments/{id}", 999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PAYMENT_NOT_FOUND"));
    }

    private String corps(Long reservationId, String montant, String moyen) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("reservationId", reservationId);
        body.put("montant", new BigDecimal(montant));
        body.put("moyen", moyen);
        return objectMapper.writeValueAsString(body);
    }
}
