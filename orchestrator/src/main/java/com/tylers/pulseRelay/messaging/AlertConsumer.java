package com.tylers.pulseRelay.messaging;

import com.tylers.pulseRelay.config.RabbitMQConfig;
import com.tylers.pulseRelay.dto.IncidentAlertMessage;
import com.tylers.pulseRelay.service.IncidentService;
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
public class AlertConsumer {

    private final IncidentService incidentService;

    @RabbitListener(queues = RabbitMQConfig.INCIDENTS_ALERTS_QUEUE)
    public void handleIncidentsAlerts(IncidentAlertMessage message) {
        log.info("Received incident alert: {}", message);
        incidentService.recordIncident(message);
    }
}
