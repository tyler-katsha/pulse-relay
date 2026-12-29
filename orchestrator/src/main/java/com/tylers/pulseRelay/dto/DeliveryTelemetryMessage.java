package com.tylers.pulseRelay.dto;

import jakarta.validation.constraints.*;
import lombok.Builder;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.time.Instant;
import java.util.UUID;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class) // Go -> (Spring & Python)
@Builder
public record DeliveryTelemetryMessage(
    @NotNull(message = "eventId is required") UUID eventId,
    @NotNull(message = "endpointId is required") UUID endpointId,
    @NotNull(message = "attemptNumber is required") @Min(0) int attemptNumber,
    @NotNull(message = "status is required") String status,
    @NotNull(message = "httpStatusCode is required") @Min(100) @Max(999) int httpStatusCode,
    @NotNull(message = "latencyMs is required") @Min(0) long latencyMs,
    @NotBlank(message = "latencyMs is required") String errorMessage,
    @NotNull(message = "deliveryAt is required") @PastOrPresent(message = "Created 'deliveryAt' cannot be in the future") Instant deliveryAt
) {}
