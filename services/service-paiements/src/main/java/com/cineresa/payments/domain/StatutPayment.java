package com.cineresa.payments.domain;

/**
 * Cycle de vie d'un paiement : EN_ATTENTE -> ENCAISSE -> REMBOURSE, ou EN_ATTENTE -> ECHOUE.
 */
public enum StatutPayment {
    EN_ATTENTE,
    ENCAISSE,
    ECHOUE,
    REMBOURSE
}
