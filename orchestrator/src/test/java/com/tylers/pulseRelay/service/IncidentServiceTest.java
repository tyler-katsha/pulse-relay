package com.tylers.pulseRelay.service;

import com.tylers.pulseRelay.dto.IncidentAlertMessage;
import com.tylers.pulseRelay.exception.ResourceNotFoundException;
import com.tylers.pulseRelay.mapper.IncidentMapper;
import com.tylers.pulseRelay.mapper.IncidentMapperImpl;
import com.tylers.pulseRelay.models.Incident;
import com.tylers.pulseRelay.models.WebhookEndpoint;
import com.tylers.pulseRelay.repository.IncidentRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.*;
import java.util.random.RandomGeneratorFactory;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Incident Service Testing")
class IncidentServiceTest {

    private final UUID incidentID = UUID.randomUUID();
    private final UUID tenantID = UUID.randomUUID();
    private final UUID endpointID = UUID.randomUUID();
    private final String summary = "Error rate spiked to 68.5% (baseline: 2.0%, z-score: 5.42)";

    private final IncidentAlertMessage alertMessage = IncidentAlertMessage.builder()
            .incidentId(incidentID)
            .endpointId(endpointID)
            .anomalyType("ERROR_RATE_SPIKE")
            .severity("CRITICAL")
            .zScore(2.0)
            .observedValue(68.5)
            .baselineMean(5.42)
            .summary(summary)
            .resolved(false)
            .detectedAt(Instant.now())
            .build();

    private final WebhookEndpoint endpoint = WebhookEndpoint.builder()
            .id(1L)
            .publicId(endpointID)
            .tenantId(tenantID)
            .targetUrl("http://localhost:8081/chaos/sink")
            .signingSecret("whsec_test_secret")
            .isActive(true)
            .build();


    @Spy
    private IncidentMapper incidentMapper = Mappers.getMapper(IncidentMapper.class);

    @Captor
    private ArgumentCaptor<Incident> captor;

    @Mock
    private IncidentRepository incidentRepository;

    @InjectMocks
    private IncidentService incidentService;


    @DisplayName("Record Incident Successfully")
    @Test
    void recordIncidentSuccessfully(){

        when(incidentRepository.save(any(Incident.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));


        incidentService.recordIncident(alertMessage);

        verify(incidentMapper,times(1))
                .toIncident(alertMessage);

        verify(incidentRepository,times(1))
                .save(captor.capture());

        Incident saved = captor.getValue();

        assertEquals(incidentID.toString(),saved.getIncidentId().toString());
        assertEquals(endpointID.toString(),saved.getEndpointId().toString());
        assertEquals("ERROR_RATE_SPIKE",saved.getAnomalyType());
        assertEquals("CRITICAL",saved.getSeverity());
        assertEquals(2.0,saved.getZScore());
        assertEquals(68.5,saved.getObservedValue());
        assertEquals(5.42,saved.getBaselineMean());
        assertEquals(summary,saved.getSummary());
        assertNotNull(saved.getDetectedAt());
        assertFalse(saved.isResolved());

    }

    @DisplayName("Record Incident missing incident ID")
    @Test
    void recordIncidentMissingIncidentID(){
        IncidentAlertMessage am = IncidentAlertMessage.builder()
                .endpointId(endpointID)
                .anomalyType("ERROR_RATE_SPIKE")
                .severity("CRITICAL")
                .zScore(2.0)
                .observedValue(68.5)
                .baselineMean(5.42)
                .summary(summary)
                .resolved(false)
                .detectedAt(Instant.now())
                .build();

        incidentService.recordIncident(am);

        verify(incidentMapper,times(1))
                .toIncident(am);

        verify(incidentRepository,times(1))
                .save(captor.capture());

        Incident saved = captor.getValue();

        assertNull(saved.getIncidentId());
        assertEquals(endpointID.toString(),saved.getEndpointId().toString());
        assertEquals("ERROR_RATE_SPIKE",saved.getAnomalyType());
        assertEquals("CRITICAL",saved.getSeverity());
        assertEquals(2.0,saved.getZScore());
        assertEquals(68.5,saved.getObservedValue());
        assertEquals(5.42,saved.getBaselineMean());
        assertEquals(summary,saved.getSummary());
        assertNotNull(saved.getDetectedAt());
        assertFalse(saved.isResolved());
    }

    @DisplayName("Record Incident missing endpoint ID")
    @Test
    void recordIncidentMissingEndpointID(){
        IncidentAlertMessage am = IncidentAlertMessage.builder()
                .incidentId(incidentID)
                .anomalyType("ERROR_RATE_SPIKE")
                .severity("CRITICAL")
                .zScore(2.0)
                .observedValue(68.5)
                .baselineMean(5.42)
                .summary(summary)
                .resolved(false)
                .detectedAt(Instant.now())
                .build();

        incidentService.recordIncident(am);

        verify(incidentMapper,times(1))
                .toIncident(am);

        verify(incidentRepository,times(1))
                .save(captor.capture());

        Incident saved = captor.getValue();


        assertEquals(incidentID.toString(),saved.getIncidentId().toString());
        assertNull(saved.getEndpointId());
        assertEquals("ERROR_RATE_SPIKE",saved.getAnomalyType());
        assertEquals("CRITICAL",saved.getSeverity());
        assertEquals(2.0,saved.getZScore());
        assertEquals(68.5,saved.getObservedValue());
        assertEquals(5.42,saved.getBaselineMean());
        assertEquals(summary,saved.getSummary());
        assertNotNull(saved.getDetectedAt());
        assertFalse(saved.isResolved());
    }

    @DisplayName("Record Incident missing anomaly type and severity")
    @Test
    void recordIncidentMissingAnomalyTypeAndSeverity(){
        IncidentAlertMessage am = IncidentAlertMessage.builder()
                .endpointId(endpointID)
                .incidentId(incidentID)
                .zScore(2.0)
                .observedValue(68.5)
                .baselineMean(5.42)
                .summary(summary)
                .resolved(false)
                .detectedAt(Instant.now())
                .build();

        incidentService.recordIncident(am);

        verify(incidentMapper,times(1))
                .toIncident(am);

        verify(incidentRepository,times(1))
                .save(captor.capture());

        Incident saved = captor.getValue();


        assertEquals(incidentID.toString(),saved.getIncidentId().toString());
        assertEquals(endpointID.toString(),saved.getEndpointId().toString());
        assertNull(saved.getAnomalyType());
        assertNull(saved.getSeverity());
        assertEquals(2.0,saved.getZScore());
        assertEquals(68.5,saved.getObservedValue());
        assertEquals(5.42,saved.getBaselineMean());
        assertEquals(summary,saved.getSummary());
        assertNotNull(saved.getDetectedAt());
        assertFalse(saved.isResolved());
    }

    @DisplayName("Record Incident missing ZScore, observedValue, and baselineMean")
    @Test
    void recordIncidentMissingZScoreObservedAndBaselineMean(){
        IncidentAlertMessage am = IncidentAlertMessage.builder()
                .endpointId(endpointID)
                .incidentId(incidentID)
                .anomalyType("ERROR_RATE_SPIKE")
                .severity("CRITICAL")
                .summary(summary)
                .resolved(false)
                .detectedAt(Instant.now())
                .build();

        incidentService.recordIncident(am);

        verify(incidentMapper,times(1))
                .toIncident(am);

        verify(incidentRepository,times(1))
                .save(captor.capture());

        Incident saved = captor.getValue();


        assertEquals(incidentID.toString(),saved.getIncidentId().toString());
        assertEquals(endpointID.toString(),saved.getEndpointId().toString());
        assertEquals("ERROR_RATE_SPIKE",saved.getAnomalyType());
        assertEquals("CRITICAL",saved.getSeverity());
        assertEquals(0.0,saved.getZScore());
        assertEquals(0.0,saved.getObservedValue());
        assertEquals(0.0,saved.getBaselineMean());
        assertEquals(summary,saved.getSummary());
        assertNotNull(saved.getDetectedAt());
        assertFalse(saved.isResolved());
    }

    @DisplayName("Record Incident, summary is null")
    @Test
    void recordIncidentSummaryIsNull(){
        IncidentAlertMessage am = IncidentAlertMessage.builder()
                .endpointId(endpointID)
                .incidentId(incidentID)
                .anomalyType("ERROR_RATE_SPIKE")
                .severity("CRITICAL")
                .zScore(2.0)
                .observedValue(68.5)
                .baselineMean(5.42)
                .summary(null)
                .resolved(false)
                .detectedAt(Instant.now())
                .build();

        incidentService.recordIncident(am);

        verify(incidentMapper,times(1))
                .toIncident(am);

        verify(incidentRepository,times(1))
                .save(captor.capture());

        Incident saved = captor.getValue();

        assertEquals(incidentID.toString(),saved.getIncidentId().toString());
        assertEquals(endpointID.toString(),saved.getEndpointId().toString());
        assertEquals("ERROR_RATE_SPIKE",saved.getAnomalyType());
        assertEquals("CRITICAL",saved.getSeverity());
        assertEquals(2.0,saved.getZScore());
        assertEquals(68.5,saved.getObservedValue());
        assertEquals(5.42,saved.getBaselineMean());
        assertNull(saved.getSummary());
        assertNotNull(saved.getDetectedAt());
        assertFalse(saved.isResolved());
    }

    @DisplayName("Record Incident alert message is null")
    @Test
    void recordIncidentIsNull(){
        incidentService.recordIncident(null);

        verifyNoInteractions(incidentRepository);
    }

    @DisplayName("Resolve Incident Successfully")
    @Test
    void resolveIncidentSuccessfully(){

        Incident existingIncident = Incident.builder()
                .incidentId(incidentID)
                .endpointId(endpointID)
                .resolved(false)
                .build();

        when(incidentRepository.findByIncidentIdAndTenantId(incidentID,tenantID))
                .thenReturn(Optional.of(existingIncident));

        incidentService.resolveIncident(tenantID,incidentID);

        verify(incidentRepository,times(1))
                .findByIncidentIdAndTenantId(incidentID,tenantID);
        verify(incidentRepository,times(1))
                .save(captor.capture());

        Incident saved = captor.getValue();

        assertEquals(incidentID,saved.getIncidentId());
        assertEquals(endpointID,saved.getEndpointId());
        assertEquals(tenantID,endpoint.getTenantId());
        assertTrue(saved.isResolved());
    }

    @DisplayName("Resolve Incident throws RNF")
    @Test
    void resolveIncidentThrowsRNF(){

        when(incidentRepository.findByIncidentIdAndTenantId(incidentID,tenantID))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,() -> incidentService
                .resolveIncident(tenantID,incidentID));

        verify(incidentRepository,times(1))
                .findByIncidentIdAndTenantId(incidentID,tenantID);
        verify(incidentRepository,never())
                .save(any(Incident.class));
    }

    @DisplayName("Get Tenant Incidents Successfully")
    @Test
    void getTenantIncidentsSuccessfully(){

        List<Incident> existingTenants = new ArrayList<>(List.of(
                Incident.builder()
                    .id(1L)
                    .incidentId(UUID.randomUUID())
                    .endpointId(endpointID)
                    .detectedAt(Instant.now())
                    .resolved(false)
                    .build(),
                Incident.builder()
                        .id(2L)
                        .incidentId(UUID.randomUUID())
                        .endpointId(endpointID)
                        .detectedAt(Instant.now())
                        .resolved(false)
                        .build(),
                Incident.builder()
                        .id(3L)
                        .incidentId(UUID.randomUUID())
                        .endpointId(endpointID)
                        .detectedAt(Instant.now())
                        .resolved(false)
                        .build(),
                Incident.builder()
                        .id(4L)
                        .incidentId(UUID.randomUUID())
                        .endpointId(endpointID)
                        .detectedAt(Instant.now())
                        .resolved(false)
                        .build(),
                Incident.builder()
                        .id(5L)
                        .incidentId(UUID.randomUUID())
                        .endpointId(endpointID)
                        .detectedAt(Instant.now())
                        .resolved(false)
                        .build()
        ));
        when(incidentRepository.findAllByTenantIdOrderByDetectedAtDesc(tenantID))
                .thenReturn(existingTenants);

        List<IncidentAlertMessage> values =  incidentService.getTenantIncidents(tenantID);

        assertEquals(5,values.size());
        assertEquals(endpointID,values.getFirst().endpointId());

        verify(incidentRepository,times(1))
                .findAllByTenantIdOrderByDetectedAtDesc(tenantID);
        verify(incidentMapper,times(5))
                .toDto(any(Incident.class));

    }

    @DisplayName("Get Tenant Incidents Empty")
    @Test
    void getTenantIncidentsEmpty(){
        when(incidentRepository.findAllByTenantIdOrderByDetectedAtDesc(tenantID))
                .thenReturn(Collections.emptyList());

        List<IncidentAlertMessage> values =  incidentService.getTenantIncidents(tenantID);

        assertEquals(0,values.size());

        verify(incidentRepository,times(1))
                .findAllByTenantIdOrderByDetectedAtDesc(tenantID);
        verify(incidentMapper,never())
                .toDto(any(Incident.class));
    }
}