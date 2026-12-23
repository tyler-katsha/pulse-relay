package com.tylers.pulseRelay.dto;
import com.fasterxml.jackson.annotation.JsonRawValue;
import com.tylers.pulseRelay.enums.EventStatus;
import com.tylers.pulseRelay.models.EventLog;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;
import java.time.Instant;
import java.util.UUID;
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record EventLogResponse(
        UUID eventId,
        UUID tenantId,
        UUID endpointId,
        String idempotencyKey,
        String eventType,
        @JsonRawValue String payload,
        EventStatus status,
        int attemptCount,
        Integer lastHttpStatus,
        Instant createdAt,
        Instant updatedAt
) {
    public static EventLogResponse from(EventLog event) {
        return new EventLogResponse(
                event.getEventId(),
                event.getTenantId(),
                event.getWebhookEndpoint().getPublicId(),
                event.getIdempotencyKey(),
                event.getEventType(),
                event.getPayload() != null ? event.getPayload() : "{}",
                event.getStatus(),
                event.getAttemptCount(),
                event.getLastHttpStatus(),
                event.getCreatedAt(),
                event.getUpdatedAt()
        );
    }
}
