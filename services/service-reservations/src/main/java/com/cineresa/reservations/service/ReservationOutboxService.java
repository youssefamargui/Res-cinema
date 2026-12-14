package com.cineresa.reservations.service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cineresa.reservations.domain.OutboxEvent;
import com.cineresa.reservations.domain.Reservation;
import com.cineresa.reservations.repository.OutboxEventRepository;
import com.cineresa.reservations.repository.ReservationRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

@Service
public class ReservationOutboxService {

    private final ReservationRepository reservationRepository;
    private final OutboxEventRepository outboxRepository;
    private final ObjectMapper objectMapper;

    public ReservationOutboxService(ReservationRepository reservationRepository,
                                    OutboxEventRepository outboxRepository,
                                    ObjectMapper objectMapper) {
        this.reservationRepository = reservationRepository;
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public Reservation saveWithEvent(Reservation reservation,
                                    String eventType,
                                    String routingKey,
                                    Map<String, Object> data) {
        Reservation saved = reservationRepository.save(reservation);
        enqueue(eventType, routingKey, data);
        return saved;
    }

    private void enqueue(String eventType, String routingKey, Map<String, Object> data) {
        String eventId = UUID.randomUUID().toString();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", eventId);
        payload.put("eventType", eventType);
        payload.put("occurredAt", Instant.now().toString());
        payload.put("correlationId", correlationId());
        payload.put("data", data);

        try {
            outboxRepository.save(OutboxEvent.builder()
                    .eventId(eventId)
                    .eventType(eventType)
                    .routingKey(routingKey)
                    .payload(objectMapper.writeValueAsString(payload))
                    .build());
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("impossible de sérialiser l'événement " + eventType, ex);
        }
    }

    private String correlationId() {
        String correlationId = MDC.get("correlationId");
        return correlationId == null || correlationId.isBlank()
                ? UUID.randomUUID().toString()
                : correlationId;
    }
}
