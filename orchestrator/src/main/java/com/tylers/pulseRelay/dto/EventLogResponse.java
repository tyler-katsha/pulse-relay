package com.tylers.pulseRelay.dto;
import com.fasterxml.jackson.annotation.JsonRawValue;
import com.tylers.pulseRelay.enums.EventStatus;
import com.tylers.pulseRelay.models.EventLog;
import jakarta.validation.constraints.*;
import lombok.Builder;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;
import java.time.Instant;
import java.util.UUID;
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@Builder
public record EventLogResponse(
        @NotNull(message = "eventId is required") UUID eventId,
        @NotNull(message = "tenantId is required") UUID tenantId,
        @NotNull(message = "endpointId is required") UUID endpointId,
        @NotBlank(message = "idempotencyKey is required") String idempotencyKey,
        String eventType,
        @NotBlank @JsonRawValue String payload,
        @NotNull(message = "status is required") EventStatus status,
        @Min(0) Integer attemptCount,
        @Min(100) @Max(999) Integer lastHttpStatus,
        @NotNull(message = "createdAt is required") @PastOrPresent(message = "Created 'createdAt' cannot be in the future") Instant createdAt,
        @NotNull(message = "updatedAt is required") @PastOrPresent(message = "Created 'updatedAt' cannot be in the future") Instant updatedAt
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
