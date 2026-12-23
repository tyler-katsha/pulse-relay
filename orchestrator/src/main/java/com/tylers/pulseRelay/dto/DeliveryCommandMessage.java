package com.tylers.pulseRelay.dto;

import lombok.Builder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.util.UUID;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class) // (Spring -> Go)
@Builder
public record DeliveryCommandMessage(
        UUID eventId,
        UUID endpointId,
        String targetUrl,
        String signingSecret,
        String eventType,
        JsonNode payload,
        int attemptNumber,
        int maxAttempts
) {
}
