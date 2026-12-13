package com.cineresa.reservations.service;

import java.io.IOException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.Map;

import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.cineresa.reservations.domain.OutboxEvent;
import com.cineresa.reservations.repository.OutboxEventRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

@Component
@ConditionalOnProperty(name = "cineresa.outbox.enabled", havingValue = "true", matchIfMissing = true)
public class ReservationOutboxRelay {

    static final String EXCHANGE = "cineresa.events";

    private final OutboxEventRepository outboxRepository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public ReservationOutboxRelay(OutboxEventRepository outboxRepository,
                                  RabbitTemplate rabbitTemplate,
                                  ObjectMapper objectMapper) {
        this.outboxRepository = outboxRepository;
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedDelayString = "${cineresa.outbox.poll-interval:1000}")
    @Transactional
    public void publishPending() {
        for (OutboxEvent event : outboxRepository.findTop50ByPublishedAtIsNullOrderByIdAsc()) {
            try {
                Map<String, Object> payload = objectMapper.readValue(
                        event.getPayload(), new TypeReference<>() { });
                CorrelationData correlation = new CorrelationData(event.getEventId());
                rabbitTemplate.convertAndSend(EXCHANGE, event.getRoutingKey(), payload, correlation);
                var confirmation = correlation.getFuture().get(5, TimeUnit.SECONDS);
                if (!confirmation.isAck() || correlation.getReturned() != null) {
                    throw new IllegalStateException("RabbitMQ n'a pas routé l'événement " + event.getEventId());
                }
                event.setPublishedAt(java.time.LocalDateTime.now());
            } catch (IOException ex) {
                throw new IllegalStateException("payload invalide dans l'outbox " + event.getEventId(), ex);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("attente de l'accusé RabbitMQ interrompue", ex);
            } catch (ExecutionException | TimeoutException ex) {
                throw new IllegalStateException("aucun accusé RabbitMQ pour " + event.getEventId(), ex);
            }
        }
    }
}
