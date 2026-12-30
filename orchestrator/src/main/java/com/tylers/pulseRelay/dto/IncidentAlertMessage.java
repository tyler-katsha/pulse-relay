package com.tylers.pulseRelay.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import lombok.Builder;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.time.Instant;
import java.util.UUID;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class) // Python -> (Spring & Go)
@Builder
public record IncidentAlertMessage(
        @NotNull(message = "incidentID is required") UUID incidentId,
        @NotNull(message = "endpointId is required") UUID endpointId,
        @NotBlank(message = "anomalyType is required") String anomalyType,
        @NotBlank(message = "severity is required") String severity,
        @NotNull(message = "zScore is required") double zScore,
        @NotNull(message = "observedValue is required") double observedValue,
        @NotNull(message = "baselineMean is required") double baselineMean,
        @NotBlank(message = "summary is required") String summary,
        @NotNull(message = "resolved is required") boolean resolved,
        @NotNull(message = "detectedAt is required") @PastOrPresent(message = "Created 'detectedAt' cannot be in the future") Instant detectedAt
) {}
