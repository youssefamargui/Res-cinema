package com.cineresa.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Queue;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.cineresa.notification.repository.NotificationRepository;
import com.cineresa.notification.service.NotificationService;

@SpringBootTest
@ActiveProfiles("test")
class NotificationsApiTest {

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    @Qualifier("reservationConfirmedQueue")
    private Queue reservationConfirmedQueue;

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();
    }

    @Test
    void evenementRejoueNeProduitPasDeuxNotifications() {
        Map<String, Object> event = Map.of(
                "eventId", "event-1",
                "eventType", "reservation.confirmed",
                "occurredAt", "2026-12-13T20:15:00Z",
                "correlationId", "correlation-1",
                "data", Map.of(
                        "email", "amal@example.com",
                        "filmTitre", "Dune",
                        "nombrePlaces", 2,
                        "codeQR", "QR-42"));

        notificationService.process(event);
        notificationService.process(event);

        assertEquals(1, notificationRepository.count());
        var saved = notificationRepository.findByEventId("event-1").orElseThrow();
        assertEquals("amal@example.com", saved.getRecipient());
        org.junit.jupiter.api.Assertions.assertTrue(saved.getContent().contains("QR-42"));
    }

    @Test
    void evenementSansDestinataireEstRejetePourAtteindreLaDlq() {
        Map<String, Object> event = Map.of(
                "eventId", "event-invalid",
                "eventType", "reservation.cancelled",
                "correlationId", "correlation-1",
                "data", Map.of("reservationId", 42));

        assertThrows(IllegalArgumentException.class, () -> notificationService.process(event));
        assertEquals(0, notificationRepository.count());
    }

    @Test
    void queueDeNotificationEstDurableEtDeclareLaDlq() {
        assertTrue(reservationConfirmedQueue.isDurable());
        assertEquals("cineresa.events.dlx",
                reservationConfirmedQueue.getArguments().get("x-dead-letter-exchange"));
        assertEquals("cineresa.events.dlq",
                reservationConfirmedQueue.getArguments().get("x-dead-letter-routing-key"));
    }
}
