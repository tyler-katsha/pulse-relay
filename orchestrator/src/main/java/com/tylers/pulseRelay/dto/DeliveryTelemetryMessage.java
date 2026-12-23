package com.tylers.pulseRelay.dto;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.time.Instant;
import java.util.UUID;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class) // Go -> (Spring & Python)
public record DeliveryTelemetryMessage(
   UUID eventId,
   UUID endpointId,
   int attemptNumber,
   String status,
   int httpStatuCode,
   long latencyMs,
   String errorMessage,
   Instant deliveryAt
) {}
