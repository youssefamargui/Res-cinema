package com.cineresa.payments.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.cineresa.payments.domain.Payment;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findByReservationIdOrderByDateCreationDesc(Long reservationId);

    boolean existsByReservationId(Long reservationId);
}
