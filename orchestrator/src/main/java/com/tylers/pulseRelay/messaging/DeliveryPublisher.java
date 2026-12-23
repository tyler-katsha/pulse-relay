package com.tylers.pulseRelay.messaging;

import com.tylers.pulseRelay.config.RabbitMQConfig;
import com.tylers.pulseRelay.dto.DeliveryCommandMessage;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class DeliveryPublisher {

    private final RabbitTemplate rabbitTemplate;

    public void publish(DeliveryCommandMessage commandMessage) {
        CorrelationData data = new CorrelationData(commandMessage.eventId().toString());

        rabbitTemplate.convertAndSend(
                RabbitMQConfig.EXCHANGE,
                "delivery.command",
                commandMessage,
                data);
    }



}
