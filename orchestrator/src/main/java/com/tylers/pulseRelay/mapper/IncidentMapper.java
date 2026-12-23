package com.tylers.pulseRelay.mapper;

import com.tylers.pulseRelay.dto.IncidentAlertMessage;
import com.tylers.pulseRelay.models.Incident;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface IncidentMapper {
    Incident toIncident(IncidentAlertMessage message);
    IncidentAlertMessage toDto(Incident incident);
}
