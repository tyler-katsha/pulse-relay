package com.tylers.pulseRelay.mapper;

import com.tylers.pulseRelay.dto.IncidentAlertMessage;
import com.tylers.pulseRelay.models.Incident;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface IncidentMapper {

    @Mapping(target = "id",ignore = true)
    @Mapping(target = "resolved",constant = "false")
    Incident toIncident(IncidentAlertMessage message);
    IncidentAlertMessage toDto(Incident incident);
}
