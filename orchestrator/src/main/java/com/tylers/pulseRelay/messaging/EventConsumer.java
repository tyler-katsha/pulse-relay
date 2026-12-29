package com.tylers.pulseRelay.messaging;

import com.tylers.pulseRelay.config.RabbitMQConfig;
import com.tylers.pulseRelay.dto.DeliveryCommandMessage;
import com.tylers.pulseRelay.dto.EventIngestedMessage;
import com.tylers.pulseRelay.exception.ResourceNotFoundException;
import com.tylers.pulseRelay.service.EventService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Component
@RequiredArgsConstructor
@Slf4j
@Validated
public class EventConsumer {

    private final EventService eventService;
    private final DeliveryPublisher publisher;

    @RabbitListener(queues = RabbitMQConfig.EVENTS_INGESTED_QUEUE)
    public void handleIngestedQueue(@Valid EventIngestedMessage message) {
        if(message == null)
            throw new IllegalArgumentException("Cannot have a null object");
        try {
            DeliveryCommandMessage command = eventService.registerAndBuildCommand(message);
            publisher.publish(command);
        } catch(DataIntegrityViolationException e) {
            log.warn("Duplicate idempotency key ignored: {}",message.idempotencyKey());
        } catch (ResourceNotFoundException e) {
            log.warn("Resource not found: {}",e.getMessage());
        }
    }

}
