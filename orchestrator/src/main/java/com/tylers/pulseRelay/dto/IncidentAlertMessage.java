package com.tylers.pulseRelay.dto;

import lombok.Builder;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.time.Instant;
import java.util.UUID;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class) // Python -> (Spring & Go)
@Builder
public record IncidentAlertMessage(
        UUID incidentId,
        UUID endpointId,
        String anomalyType,
        String severity,
        double zScore,
        double observedValue,
        double baselineMean,
        String summary,
        boolean resolved,
        Instant detectedAt
) {}
