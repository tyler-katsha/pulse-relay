package com.tylers.pulseRelay.dto;

import com.tylers.pulseRelay.models.Incident;
import jakarta.validation.constraints.*;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.time.Instant;
import java.util.UUID;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record IncidentResponse(
        @NotNull(message = "incidentID is required") UUID incidentId,
        @NotNull(message = "endpointId is required") UUID endpointId,
        @NotBlank(message = "anomalyType is required") String anomalyType,
        @NotBlank(message = "severity is required") String severity,
        @NotNull(message = "zScore is required") double zScore,
        @NotNull(message = "observedValue is required") double observedValue,
        @NotNull(message = "baselineMean is required") double baselineMean,
        String summary,
        @NotNull(message = "resolved is required") boolean resolved,
        @NotNull(message = "detectedAt is required") @PastOrPresent(message = "Created 'detectedAt' cannot be in the future") Instant detectedAt
) {
    public static IncidentResponse from(Incident incident) {
        return new IncidentResponse(
                incident.getIncidentId(),
                incident.getEndpointId(),
                incident.getAnomalyType(),
                incident.getSeverity(),
                incident.getZScore(),
                0.0, // Populate if you add observed_value / baseline_mean columns to Incident
                0.0,
                incident.getSummary(),
                incident.isResolved(),
                incident.getDetectedAt()
        );
    }
}
