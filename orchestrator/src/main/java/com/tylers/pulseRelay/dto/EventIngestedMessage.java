package com.tylers.pulseRelay.dto;

import com.fasterxml.jackson.annotation.JsonRawValue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import lombok.Builder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.time.Instant;
import java.util.UUID;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class) // (Go -> Spring)
@Builder
public record EventIngestedMessage(
        @NotNull(message = "eventId is required") UUID eventId,
        @NotNull(message = "tenantId is required") UUID tenantId,
        @NotNull(message = "endpointId is required") UUID endpointId,
        @NotBlank(message = "idempotencyKey is required") String idempotencyKey,
        @NotBlank(message = "eventType is required") String eventType,
        @NotNull(message = "payload is required") @JsonRawValue JsonNode payload,
        @NotNull(message = "createdAt is required") @PastOrPresent(message = "Created 'createdAt' cannot be in the future") Instant createdAt
) {
}
