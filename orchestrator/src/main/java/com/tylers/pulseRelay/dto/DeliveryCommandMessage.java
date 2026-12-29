package com.tylers.pulseRelay.dto;

import com.fasterxml.jackson.annotation.JsonRawValue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.util.UUID;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class) // (Spring -> Go)
@Builder
public record DeliveryCommandMessage(
        @NotNull(message = "eventId is required") UUID eventId,
        @NotNull(message = "endpointId is required") UUID endpointId,
        @NotBlank(message = "targetUrl is required") String targetUrl,
        @NotBlank(message = "signingSecret is required") String signingSecret,
        String eventType,
        @NotNull(message = "payload is required") @JsonRawValue JsonNode payload,
        @NotNull(message = "attemptNumber is required") @Min(0) int attemptNumber,
        @NotNull(message = "maxAttempts is required") @Min(0) int maxAttempts
) {
}
