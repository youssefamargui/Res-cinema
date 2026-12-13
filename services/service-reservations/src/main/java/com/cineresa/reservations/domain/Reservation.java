package com.cineresa.reservations.domain;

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
 * Unite de traitement du projet : la reservation.
 * <p>userId, projectionId et paymentId sont des references DISTANTES (identifiants simples),
 * jamais des associations JPA : chaque service possede sa propre base.
 */
@Entity
@Table(name = "reservations")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Reference lisible et unique, format CR-AAAA-NNNNNN. */
    @Column(nullable = false, unique = true, length = 20)
    private String reference;

    /** Reference DISTANTE vers service-utilisateurs. */
    @Column(nullable = false)
    private Long userId;

    @Column(length = 254)
    private String userEmail;

    @Column(length = 120)
    private String userName;

    /** Reference DISTANTE vers service-films (seance). */
    @Column(nullable = false)
    private Long projectionId;

    @Column(nullable = false)
    private int nombrePlaces;

    /** montant = tarifUnitaire x nombrePlaces, calcule cote serveur (RG-01). */
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal montant;

    /** Nul tant que la reservation n'est pas confirmee (RG-07). */
    @Column(unique = true, length = 80)
    private String codeQR;

    /** Reference DISTANTE vers service-paiements, nulle avant paiement. */
    private Long paymentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StatutReservation statut;

    @Column(nullable = false, updatable = false)
    private LocalDateTime dateCreation;

    private LocalDateTime dateMiseAJour;

    @PrePersist
    void onCreate() {
        this.dateCreation = LocalDateTime.now();
        this.dateMiseAJour = this.dateCreation;
    }

    /** Toute transition de statut passe par le service, qui horodate le changement. */
    public void changerStatut(StatutReservation nouveau) {
        this.statut = nouveau;
        this.dateMiseAJour = LocalDateTime.now();
    }
}
