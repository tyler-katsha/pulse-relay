package com.tylers.pulseRelay.messaging;

import com.tylers.pulseRelay.config.RabbitMQConfig;
import com.tylers.pulseRelay.dto.DeliveryCommandMessage;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Component
@RequiredArgsConstructor
@Validated
public class DeliveryPublisher {

    private final RabbitTemplate rabbitTemplate;

    public void publish(@Valid DeliveryCommandMessage commandMessage) {
        if(commandMessage == null) return;
        CorrelationData data = new CorrelationData(commandMessage.eventId().toString());

        rabbitTemplate.convertAndSend(
                RabbitMQConfig.EXCHANGE,
                "delivery.command",
                commandMessage,
                data);
    }



}
