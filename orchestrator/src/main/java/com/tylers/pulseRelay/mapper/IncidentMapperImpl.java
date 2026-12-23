package com.tylers.pulseRelay.mapper;

import com.tylers.pulseRelay.dto.IncidentAlertMessage;
import com.tylers.pulseRelay.models.Incident;
import org.springframework.stereotype.Component;

@Component
public class IncidentMapperImpl implements IncidentMapper{
    @Override
    public Incident toIncident(IncidentAlertMessage message) {
        return Incident.builder()
                .incidentId(message.incidentId())
                .endpointId(message.endpointId())
                .anomalyType(message.anomalyType())
                .severity(message.severity())
                .zScore(message.zScore())
                .summary(message.summary())
                .resolved(false)
                .detectedAt(message.detectedAt())
                .build();
    }

    @Override
    public IncidentAlertMessage toDto(Incident incident) {
        return IncidentAlertMessage.builder()
                .incidentId(incident.getIncidentId())
                .endpointId(incident.getEndpointId())
                .anomalyType(incident.getAnomalyType())
                .severity(incident.getSeverity())
                .zScore(incident.getZScore())
                .summary(incident.getSummary())
                .detectedAt(incident.getDetectedAt())
                .build();
    }
}
