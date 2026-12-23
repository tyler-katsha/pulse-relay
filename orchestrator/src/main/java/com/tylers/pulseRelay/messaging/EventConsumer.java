package com.tylers.pulseRelay.messaging;

import com.tylers.pulseRelay.config.RabbitMQConfig;
import com.tylers.pulseRelay.dto.DeliveryCommandMessage;
import com.tylers.pulseRelay.dto.EventIngestedMessage;
import com.tylers.pulseRelay.exception.ResourceNotFoundException;
import com.tylers.pulseRelay.service.EventService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class EventConsumer {

    private final EventService eventService;
    private final DeliveryPublisher publisher;

    @RabbitListener(queues = RabbitMQConfig.EVENTS_INGESTED_QUEUE)
    public void handleIngestedQueue(EventIngestedMessage message) {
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
