package com.cineresa.payments.dto;

import java.math.BigDecimal;

import com.cineresa.payments.domain.MoyenPaiement;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

public record PaymentRequest(

        @NotNull(message = "la reservation est obligatoire")
        Long reservationId,

        @NotNull(message = "le montant est obligatoire")
        @DecimalMin(value = "0.01", message = "le montant doit etre strictement positif")
        BigDecimal montant,

        @NotNull(message = "le moyen de paiement est obligatoire")
        MoyenPaiement moyen
) {
}
