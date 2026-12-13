package com.cineresa.reservations.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.cineresa.reservations.domain.Reservation;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    List<Reservation> findByUserIdOrderByDateCreationDesc(Long userId);

    Optional<Reservation> findByReference(String reference);

    Optional<Reservation> findByCodeQR(String codeQR);

    boolean existsByProjectionId(Long projectionId);

    long countByReferenceStartingWith(String prefix);
}
