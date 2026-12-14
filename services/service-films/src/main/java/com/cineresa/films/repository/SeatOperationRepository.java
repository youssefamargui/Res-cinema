package com.cineresa.films.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.cineresa.films.domain.SeatOperation;

public interface SeatOperationRepository extends JpaRepository<SeatOperation, Long> {

    Optional<SeatOperation> findByProjectionIdAndOperationId(Long projectionId, String operationId);
}
