package com.tylers.pulseRelay.dto;

import com.tylers.pulseRelay.models.Incident;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.time.Instant;
import java.util.UUID;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record IncidentResponse(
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
