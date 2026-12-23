package com.tylers.pulseRelay.messaging;

import com.tylers.pulseRelay.config.RabbitMQConfig;
import com.tylers.pulseRelay.dto.DeliveryCommandMessage;
import com.tylers.pulseRelay.service.EventService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class DQListener {

    private final EventService eventService;
    @RabbitListener(queues = RabbitMQConfig.DELIVERY_DLQ)
    public void processFailedMessages(DeliveryCommandMessage failedCommand) {
        log.error("Event moved to DLQ after max retries | eventId={} endpointId={} attempts={}", failedCommand.eventId(), failedCommand.endpointId(), failedCommand.attemptNumber());
        eventService.markAsFailed(failedCommand.eventId());
    }
}
