package com.cineresa.payments.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.cineresa.payments.domain.OutboxEvent;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    List<OutboxEvent> findTop50ByPublishedAtIsNullOrderByIdAsc();
}
