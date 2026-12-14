package com.cineresa.reservations.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.cineresa.reservations.domain.OutboxEvent;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    List<OutboxEvent> findTop50ByPublishedAtIsNullOrderByIdAsc();
}
