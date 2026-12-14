package com.cineresa.notification.messaging;

import java.util.Map;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.cineresa.notification.service.NotificationService;

@Component
public class NotificationListener {

    private final NotificationService notificationService;

    public NotificationListener(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @RabbitListener(queues = "notification.reservation-confirmed")
    public void onReservationConfirmed(Map<String, Object> event) {
        notificationService.process(event);
    }

    @RabbitListener(queues = "notification.reservation-cancelled")
    public void onReservationCancelled(Map<String, Object> event) {
        notificationService.process(event);
    }

    @RabbitListener(queues = "notification.payment-refunded")
    public void onPaymentRefunded(Map<String, Object> event) {
        notificationService.process(event);
    }
}
