package com.tylers.pulseRelay.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String EXCHANGE = "pulserelay.exchange";
    public static final String DLX_EXCHANGE = "pulserelay.dlx";

    public static final String EVENTS_INGESTED_QUEUE = "events.ingested.queue";
    public static final String DELIVERY_COMMANDS_QUEUE = "delivery.commands.queue";
    public static final String INCIDENTS_ALERTS_QUEUE = "incidents.alerts.queue";
    public static final String DELIVERY_DLQ = "delivery.dlq";

    @Bean
    public TopicExchange pulseRelayExchange(){
        return new TopicExchange(EXCHANGE);
    }

    @Bean
    public DirectExchange deadLetterExchange(){
        return new DirectExchange(DLX_EXCHANGE);
    }

    @Bean
    public Queue eventsIngestQueue(){
        return QueueBuilder.durable(EVENTS_INGESTED_QUEUE)
                .withArgument("x-dead-letter-exchange",DLX_EXCHANGE)
                .withArgument("x-dead-letter-routing-key","delivery.dead")
                .build();
    }

    @Bean
    public Queue deliveryCommandsQueue(){
        return QueueBuilder.durable(DELIVERY_COMMANDS_QUEUE).build();
    }

    @Bean
    public Queue incidentsAlertsQueue(){
        return QueueBuilder.durable(INCIDENTS_ALERTS_QUEUE).build();
    }

    @Bean
    public Queue deliveryDlq(){
        return QueueBuilder.durable(DELIVERY_DLQ).build();
    }

    @Bean
    public Binding bindEventsIngested(){
        return BindingBuilder.bind(eventsIngestQueue())
                .to(pulseRelayExchange())
                .with("event.ingested");
    }

    @Bean
    public Binding bindDeliveryCommands(){
        return BindingBuilder.bind(deliveryCommandsQueue())
                .to(pulseRelayExchange())
                .with("delivery.command");
    }

    @Bean
    public Binding bindIncidentsAlerts(){
        return BindingBuilder.bind(incidentsAlertsQueue())
                .to(pulseRelayExchange())
                .with("incident.alert");
    }

    @Bean
    public Binding bindDeliveryDlq(){
        return BindingBuilder.bind(deliveryDlq())
                .to(deadLetterExchange())
                .with("delivery.dead");
    }

    @Bean
    public MessageConverter jsonMessageConverter(){
        return new JacksonJsonMessageConverter();
    }


}
