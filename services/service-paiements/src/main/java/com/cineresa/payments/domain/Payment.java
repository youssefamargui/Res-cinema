package com.cineresa.payments.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Encaissement d'une reservation. reservationId est une reference DISTANTE
 * (aucune FK inter-services), verifiee par OpenFeign avant tout encaissement.
 */
@Entity
@Table(name = "payments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long reservationId;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal montant;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MoyenPaiement moyen;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutPayment statut;

    /** Identifiant de la transaction simulee : unique, garantit l'unicite comptable. */
    @Column(unique = true, length = 60)
    private String referenceExterne;

    @Column(nullable = false, updatable = false)
    private LocalDateTime dateCreation;

    private LocalDateTime datePaiement;

    private LocalDateTime dateRemboursement;

    @PrePersist
    void onCreate() {
        this.dateCreation = LocalDateTime.now();
    }
}
