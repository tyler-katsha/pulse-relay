package com.tylers.pulseRelay.messaging;

import com.tylers.pulseRelay.config.RabbitMQConfig;
import com.tylers.pulseRelay.dto.DeliveryCommandMessage;
import com.tylers.pulseRelay.service.EventService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Component
@RequiredArgsConstructor
@Slf4j
@Validated
public class DQListener {

    private final EventService eventService;
    @RabbitListener(queues = RabbitMQConfig.DELIVERY_DLQ)
    public void processFailedMessages(@Valid DeliveryCommandMessage failedCommand) {
        if(failedCommand == null) return;
        log.error("Event moved to DLQ after max retries | eventId={} endpointId={} attempts={}", failedCommand.eventId(), failedCommand.endpointId(), failedCommand.attemptNumber());
        eventService.markAsFailed(failedCommand.eventId());
    }
}
