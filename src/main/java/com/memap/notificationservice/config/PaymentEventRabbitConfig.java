package com.memap.notificationservice.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableRabbit
public class PaymentEventRabbitConfig {
    public static final String EXCHANGE = "payment.events";
    public static final String ROUTING_KEY = "subscription.expired";

    @Bean
    public TopicExchange paymentEventsExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    public Queue subscriptionExpiredQueue() {
        return new Queue("notification-payment-events", true);
    }

    @Bean
    public Binding subscriptionExpiredBinding(Queue subscriptionExpiredQueue, TopicExchange paymentEventsExchange) {
        return BindingBuilder.bind(subscriptionExpiredQueue).to(paymentEventsExchange).with(ROUTING_KEY);
    }

    @Bean
    public Jackson2JsonMessageConverter paymentEventMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
