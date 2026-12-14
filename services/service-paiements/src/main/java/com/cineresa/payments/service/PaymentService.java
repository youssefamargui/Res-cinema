package com.cineresa.payments.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cineresa.payments.client.ReservationClient;
import com.cineresa.payments.client.dto.ReservationDto;
import com.cineresa.payments.domain.Payment;
import com.cineresa.payments.domain.StatutPayment;
import com.cineresa.payments.dto.PaymentRequest;
import com.cineresa.payments.dto.PaymentResponse;
import com.cineresa.payments.exception.BusinessRuleException;
import com.cineresa.payments.exception.ResourceNotFoundException;
import com.cineresa.payments.remote.RemoteCallProtector;
import com.cineresa.payments.repository.PaymentRepository;

/**
 * Encaissement simule : aucun prestataire reel, mais toutes les verifications metier
 * sont faites (reservation existante, payable, montant coherent).
 */
@Service
@Transactional(readOnly = true)
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private static final String STATUT_EN_ATTENTE = "EN_ATTENTE_PAIEMENT";

    private final PaymentRepository paymentRepository;
    private final ReservationClient reservationClient;
    private final PaymentOutboxService outboxService;
    private final RemoteCallProtector remoteCallProtector;

    /** Plafond de simulation : au-dela, l'encaissement est refuse (demonstration d'echec). */
    @Value("${cineresa.paiements.plafond:1000.00}")
    private BigDecimal plafond;

    public PaymentService(PaymentRepository paymentRepository,
                          ReservationClient reservationClient,
                          PaymentOutboxService outboxService,
                          RemoteCallProtector remoteCallProtector) {
        this.paymentRepository = paymentRepository;
        this.reservationClient = reservationClient;
        this.outboxService = outboxService;
        this.remoteCallProtector = remoteCallProtector;
    }

    public List<PaymentResponse> findAll(Long reservationId) {
        List<Payment> payments = reservationId == null
                ? paymentRepository.findAll()
                : paymentRepository.findByReservationIdOrderByDateCreationDesc(reservationId);
        return payments.stream().map(PaymentResponse::from).toList();
    }

    public PaymentResponse findById(Long id) {
        return PaymentResponse.from(load(id));
    }

    @Transactional
    public PaymentResponse pay(PaymentRequest request) {
        ReservationDto reservation = remoteCallProtector.executeRead("reservations",
                () -> reservationClient.exists(request.reservationId()));

        if (!STATUT_EN_ATTENTE.equals(reservation.statut())) {
            throw new BusinessRuleException("RESERVATION_NOT_PAYABLE",
                    "la reservation " + reservation.id() + " n'est pas en attente de paiement (statut : "
                            + reservation.statut() + ")", 409);
        }
        if (reservation.montant().compareTo(request.montant()) != 0) {
            throw new BusinessRuleException("MONTANT_INCOHERENT",
                    "le montant fourni (" + request.montant() + ") differe du montant de la reservation ("
                            + reservation.montant() + ")", 409);
        }

        boolean accepte = request.montant().compareTo(plafond) <= 0;

        Payment payment = Payment.builder()
                .reservationId(reservation.id())
                .montant(reservation.montant())
                .moyen(request.moyen())
                .referenceExterne("PAY-" + UUID.randomUUID().toString().toUpperCase())
                .statut(accepte ? StatutPayment.ENCAISSE : StatutPayment.ECHOUE)
                .datePaiement(accepte ? LocalDateTime.now() : null)
                .build();

        payment = paymentRepository.save(payment);
        log.info("paiement {} pour la reservation {} : {}", payment.getReferenceExterne(),
                payment.getReservationId(), payment.getStatut());
        return PaymentResponse.from(payment);
    }

    /**
     * Remboursement : uniquement si le paiement a ete encaisse, et une seule fois (RG-05).
     */
    @Transactional
    public PaymentResponse refund(Long id) {
        Payment payment = load(id);
        if (payment.getStatut() != StatutPayment.ENCAISSE) {
            throw new BusinessRuleException("REFUND_NOT_ALLOWED",
                    "seul un paiement ENCAISSE peut etre rembourse (statut : " + payment.getStatut() + ")", 409);
        }
        var contact = remoteCallProtector.executeRead("reservations",
                () -> reservationClient.contact(payment.getReservationId()));
        payment.setStatut(StatutPayment.REMBOURSE);
        payment.setDateRemboursement(LocalDateTime.now());
        log.info("remboursement du paiement {} (reservation {})", payment.getReferenceExterne(),
                payment.getReservationId());
        Payment saved = paymentRepository.save(payment);
        outboxService.enqueueRefund(Map.of("paymentId", saved.getId(),
                "reservationId", saved.getReservationId(),
                "email", contact.email(),
                "montant", saved.getMontant()));
        return PaymentResponse.from(saved);
    }

    private Payment load(Long id) {
        return paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("PAYMENT_NOT_FOUND",
                        "aucun paiement avec l'identifiant " + id));
    }
}
