package com.cineresa.reservations.domain;

/**
 * Cycle de vie d'une reservation (RG-09) :
 * EN_ATTENTE_PAIEMENT -> CONFIRMEE -> REMBOURSEE, ou EN_ATTENTE_PAIEMENT -> ANNULEE.
 */
public enum StatutReservation {
    EN_ATTENTE_PAIEMENT,
    CONFIRMEE,
    ANNULEE,
    REMBOURSEE
}
