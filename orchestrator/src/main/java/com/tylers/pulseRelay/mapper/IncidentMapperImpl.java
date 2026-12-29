package com.tylers.pulseRelay.mapper;

import com.tylers.pulseRelay.dto.IncidentAlertMessage;
import com.tylers.pulseRelay.models.Incident;
import org.springframework.stereotype.Component;

@Component
public class IncidentMapperImpl implements IncidentMapper{
    @Override
    public Incident toIncident(IncidentAlertMessage message) {

        if(message == null) return null;
        return Incident.builder()
                .incidentId(message.incidentId())
                .endpointId(message.endpointId())
                .anomalyType(message.anomalyType())
                .severity(message.severity())
                .zScore(message.zScore())
                .observedValue(message.observedValue())
                .baselineMean(message.baselineMean())
                .summary(message.summary())
                .resolved(message.resolved())
                .detectedAt(message.detectedAt())
                .build();
    }

    @Override
    public IncidentAlertMessage toDto(Incident incident) {

        if(incident == null) return null;

        return IncidentAlertMessage.builder()
                .incidentId(incident.getIncidentId())
                .endpointId(incident.getEndpointId())
                .anomalyType(incident.getAnomalyType())
                .severity(incident.getSeverity())
                .zScore(incident.getZScore())
                .observedValue(incident.getObservedValue())
                .baselineMean(incident.getBaselineMean())
                .summary(incident.getSummary())
                .resolved(incident.isResolved())
                .detectedAt(incident.getDetectedAt())
                .build();
    }
}
