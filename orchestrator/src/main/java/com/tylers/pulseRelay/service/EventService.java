package com.tylers.pulseRelay.service;

import com.tylers.pulseRelay.dto.DeliveryCommandMessage;
import com.tylers.pulseRelay.dto.DeliveryTelemetryMessage;
import com.tylers.pulseRelay.dto.EventIngestedMessage;
import com.tylers.pulseRelay.dto.EventLogResponse;
import com.tylers.pulseRelay.enums.EventStatus;
import com.tylers.pulseRelay.exception.ResourceNotFoundException;
import com.tylers.pulseRelay.messaging.DeliveryPublisher;
import com.tylers.pulseRelay.models.EventLog;
import com.tylers.pulseRelay.models.WebhookEndpoint;
import com.tylers.pulseRelay.repository.EventLogRepository;
import com.tylers.pulseRelay.repository.WebhookEndpointRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.exc.JsonNodeException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class EventService {

    private static final int DEFAULT_MAX_ATTEMPTS = 3;

    private final EventLogRepository eventLogRepository;
    private final WebhookEndpointRepository webhookEndpointRepository;
    private final DeliveryPublisher publisher;
    private final ObjectMapper objectMapper;

    @Transactional
    public DeliveryCommandMessage registerAndBuildCommand(EventIngestedMessage message) throws ResourceNotFoundException {

        WebhookEndpoint endpoint = webhookEndpointRepository.findByPublicIdAndTenantId(message.endpointId(),message.tenantId())
                .orElseThrow(() -> new ResourceNotFoundException("Webhook endpoint not found"));

        if(!endpoint.isActive()) {
            throw new IllegalStateException("Webhook endpoint is paused: " + message.endpointId());
        }


        String idemKey = (message.idempotencyKey() == null || message.idempotencyKey().isBlank())
                ? message.eventId().toString()
                : message.idempotencyKey();

        EventLog log = EventLog.builder()
                .eventId(message.eventId())
                .tenantId(message.tenantId())
                .webhookEndpoint(endpoint)
                .eventType(message.eventType())
                .idempotencyKey(idemKey)
                .payload(message.payload().toString())
                .status(EventStatus.PENDING)
                .attemptCount(0)
                .build();

        eventLogRepository.saveAndFlush(log);

        return DeliveryCommandMessage.builder()
                .eventId(message.eventId())
                .endpointId(message.endpointId())
                .targetUrl(endpoint.getTargetUrl())
                .signingSecret(endpoint.getSigningSecret())
                .eventType(message.eventType())
                .payload(message.payload())
                .attemptNumber(1)
                .maxAttempts(DEFAULT_MAX_ATTEMPTS)
                .build();
    }

    @Transactional
    public void updateFromTelemetry(DeliveryTelemetryMessage telemetry) {
        eventLogRepository.findByEventId(telemetry.eventId()).ifPresentOrElse(event -> {
            event.setStatus(EventStatus.valueOf(telemetry.status()));
            event.setLastHttpStatus(telemetry.httpStatusCode() == 0 ? null : telemetry.httpStatusCode());
            event.setAttemptCount(telemetry.attemptNumber());
            event.setUpdatedAt(Instant.now());
            eventLogRepository.save(event);
        },() -> log.warn("Telemetry received for unknown eventId={}", telemetry.eventId()));
    }

    @Transactional
    public void markAsFailed(UUID eventId) {
        eventLogRepository.findByEventId(eventId).ifPresentOrElse(event -> {
            event.setStatus(EventStatus.FAILED);
            event.setUpdatedAt(Instant.now());
            eventLogRepository.save(event);
        },() -> log.warn("DLQ message received for unknown eventId={}", eventId));
    }

    @Transactional(readOnly = true)
    public List<EventLogResponse> getFailedEvents(UUID tenantId) {

        List<EventLog> events = eventLogRepository.findByTenantIdAndStatusOrderByCreatedAtDesc(tenantId,EventStatus.FAILED);

        return events.stream()
                .map(EventLogResponse::from)
                .toList();
    }

    @Transactional
    public void replayEvent(UUID tenantId,UUID eventId) throws ResourceNotFoundException {
        EventLog eventLog = eventLogRepository.findByEventIdAndTenantId(eventId,tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found: " + eventId));

        if(eventLog.getStatus() != EventStatus.FAILED) {
            throw new IllegalStateException("Only FAILED events can be replayed");
        }

        requeueEvent(eventLog);
    }

    @Transactional
    public int replayAllEvent(UUID tenantId) {
        List<EventLog> failedEvents = eventLogRepository.findByTenantIdAndStatusOrderByCreatedAtDesc(tenantId,EventStatus.FAILED);

        failedEvents.forEach(this::requeueEvent);

        return failedEvents.size();
    }

    private void requeueEvent(EventLog log) {
        log.setStatus(EventStatus.PENDING);
        log.setAttemptCount(0);
        log.setUpdatedAt(Instant.now());
        eventLogRepository.save(log);

        WebhookEndpoint endpoint = log.getWebhookEndpoint();

        DeliveryCommandMessage commandMessage = DeliveryCommandMessage.builder()
                .eventId(log.getEventId())
                .endpointId(endpoint.getPublicId())
                .targetUrl(endpoint.getTargetUrl())
                .signingSecret(endpoint.getSigningSecret())
                .eventType(log.getEventType())
                .payload(parseJson(log.getPayload()))
                .attemptNumber(1)
                .maxAttempts(DEFAULT_MAX_ATTEMPTS)
                .build();

        publisher.publish(commandMessage);
    }

    private JsonNode parseJson(String payload) {
        try {
            return objectMapper.readTree(payload);
        } catch (JsonNodeException e) {
            throw new IllegalStateException("Stored event payload is invalid JSON", e);
        }
    }

}
