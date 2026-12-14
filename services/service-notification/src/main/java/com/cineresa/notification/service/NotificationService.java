package com.cineresa.notification.service;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cineresa.notification.domain.Notification;
import com.cineresa.notification.repository.NotificationRepository;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notificationRepository;

    public NotificationService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Transactional
    public void process(Map<String, Object> event) {
        String eventId = requiredString(event, "eventId");
        if (notificationRepository.findByEventId(eventId).isPresent()) {
            log.info("evenement {} deja traite, notification ignoree", eventId);
            return;
        }

        String eventType = requiredString(event, "eventType");
        String correlationId = requiredString(event, "correlationId");
        Object dataValue = event.get("data");
        if (!(dataValue instanceof Map<?, ?> data)) {
            throw new IllegalArgumentException("le champ data de l'événement doit être un objet");
        }
        String recipient = requiredString(data, "email");
        String content = render(eventType, data);
        Notification notification = notificationRepository.save(Notification.builder()
                .eventId(eventId)
                .eventType(eventType)
                .recipient(recipient)
                .content(content)
                .correlationId(correlationId)
                .build());
        log.info("[NOTIFICATION] -> {} | {} | eventId={} correlationId={}",
                notification.getRecipient(), notification.getContent(), eventId, correlationId);
    }

    private String render(String eventType, Map<?, ?> data) {
        return switch (eventType) {
            case "reservation.confirmed" -> "Billet " + optionalString(data, "filmTitre")
                    + " | " + optionalString(data, "nombrePlaces") + " place(s)"
                    + " | QR " + requiredString(data, "codeQR");
            case "reservation.cancelled" -> "Réservation " + requiredString(data, "reservationId")
                    + " annulée : " + optionalString(data, "motif")
                    + " | remboursé " + optionalString(data, "montantRembourse") + " EUR";
            case "payment.refunded" -> "Remboursement du paiement " + requiredString(data, "paymentId")
                    + " | " + optionalString(data, "montant") + " EUR";
            default -> throw new IllegalArgumentException("type d'événement non pris en charge : " + eventType);
        };
    }

    private String requiredString(Map<?, ?> values, String key) {
        Object value = values.get(key);
        if (value == null || value.toString().isBlank()) {
            throw new IllegalArgumentException("champ obligatoire absent de l'événement : " + key);
        }
        return value.toString();
    }

    private String optionalString(Map<?, ?> values, String key) {
        Object value = values.get(key);
        return value == null ? "" : value.toString();
    }
}
