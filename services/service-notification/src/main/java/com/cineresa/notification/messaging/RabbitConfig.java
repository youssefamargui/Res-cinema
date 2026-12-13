package com.cineresa.notification.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Qualifier;

@Configuration
@EnableRabbit
public class RabbitConfig {

    static final String EVENTS_EXCHANGE = "cineresa.events";
    static final String DEAD_LETTER_EXCHANGE = "cineresa.events.dlx";
    static final String DEAD_LETTER_QUEUE = "cineresa.events.dlq";
    static final String DEAD_LETTER_ROUTING_KEY = "cineresa.events.dlq";

    @Bean
    TopicExchange eventsExchange() {
        return new TopicExchange(EVENTS_EXCHANGE, true, false);
    }

    @Bean
    DirectExchange deadLetterExchange() {
        return new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);
    }

    @Bean
    Queue reservationConfirmedQueue() {
        return notificationQueue("notification.reservation-confirmed");
    }

    @Bean
    Queue reservationCancelledQueue() {
        return notificationQueue("notification.reservation-cancelled");
    }

    @Bean
    Queue paymentRefundedQueue() {
        return notificationQueue("notification.payment-refunded");
    }

    @Bean
    Queue deadLetterQueue() {
        return QueueBuilder.durable(DEAD_LETTER_QUEUE).build();
    }

    @Bean
    Binding confirmedBinding(@Qualifier("reservationConfirmedQueue") Queue reservationConfirmedQueue,
                             TopicExchange eventsExchange) {
        return BindingBuilder.bind(reservationConfirmedQueue).to(eventsExchange).with("reservation.confirmed");
    }

    @Bean
    Binding cancelledBinding(@Qualifier("reservationCancelledQueue") Queue reservationCancelledQueue,
                             TopicExchange eventsExchange) {
        return BindingBuilder.bind(reservationCancelledQueue).to(eventsExchange).with("reservation.cancelled");
    }

    @Bean
    Binding refundedBinding(@Qualifier("paymentRefundedQueue") Queue paymentRefundedQueue,
                            TopicExchange eventsExchange) {
        return BindingBuilder.bind(paymentRefundedQueue).to(eventsExchange).with("payment.refunded");
    }

    @Bean
    Binding deadLetterBinding(@Qualifier("deadLetterQueue") Queue deadLetterQueue,
                              DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(deadLetterQueue).to(deadLetterExchange).with(DEAD_LETTER_ROUTING_KEY);
    }

    @Bean
    MessageConverter rabbitMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    private Queue notificationQueue(String name) {
        return QueueBuilder.durable(name)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(DEAD_LETTER_ROUTING_KEY)
                .build();
    }
}
