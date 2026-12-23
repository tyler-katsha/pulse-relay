package com.tylers.pulseRelay.dto;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.time.Instant;
import java.util.UUID;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class) // (Go -> Spring)
public record EventIngestedMessage(
        UUID eventId,
        UUID tenantId,
        UUID endpointId,
        String idempotencyKey,
        String eventType,
        JsonNode payload,
        Instant createdAt
) {
}
