package com.cineresa.reservations.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.cineresa.reservations.domain.IdempotencyRecord;

public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecord, Long> {

    Optional<IdempotencyRecord> findByIdempotencyKey(String idempotencyKey);
}
