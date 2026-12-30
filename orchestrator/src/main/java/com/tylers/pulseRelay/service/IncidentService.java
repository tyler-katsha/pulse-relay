package com.tylers.pulseRelay.service;

import com.tylers.pulseRelay.dto.IncidentAlertMessage;
import com.tylers.pulseRelay.exception.ResourceNotFoundException;
import com.tylers.pulseRelay.mapper.IncidentMapper;
import com.tylers.pulseRelay.models.Incident;
import com.tylers.pulseRelay.repository.IncidentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class IncidentService {

    private final IncidentRepository incidentRepository;
    private final IncidentMapper incidentMapper;

    @Transactional
    public void recordIncident(IncidentAlertMessage alert) {
        if(alert == null) {
            log.warn("Received null incident alert — skipping");
            return;
        }

        var saved = incidentRepository.save(incidentMapper.toIncident(alert));
        log.info("Saved incident id={} incidentId={} endpointId={}",
                saved.getId(), saved.getIncidentId(), saved.getEndpointId());
    }


    @Transactional
    public void resolveIncident(UUID tenantId, UUID incidentId) throws ResourceNotFoundException {

        Incident incident = incidentRepository
                .findByIncidentIdAndTenantId(incidentId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found: " + incidentId));

        incident.setResolved(true);
        incidentRepository.save(incident);
    }

    @Transactional(readOnly = true)
    public List<IncidentAlertMessage> getTenantIncidents(UUID tenantId) {
        return incidentRepository
                .findAllByTenantIdOrderByDetectedAtDesc(tenantId)
                .stream()
                .map(incidentMapper::toDto)
                .toList();
    }
}
