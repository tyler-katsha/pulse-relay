package com.tylers.pulseRelay.messaging;

import com.tylers.pulseRelay.dto.IncidentAlertMessage;
import com.tylers.pulseRelay.service.IncidentService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Alert Consumer Testing")
class AlertConsumerTest {

    private final UUID incidentID = UUID.randomUUID();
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

    @Mock
    private IncidentService incidentService;

    @InjectMocks
    private AlertConsumer alertConsumer;

    @DisplayName("Handle Incident Successfully")
    @Test
    void handleIncidentSuccessfully(){

        alertConsumer.handleIncidentsAlerts(alertMessage);

        verify(incidentService,times(1))
                .recordIncident(alertMessage);
    }

    @DisplayName("Handle Incident null obj")
    @Test
    void handleIncidentNullObj(){

        alertConsumer.handleIncidentsAlerts(null);

        verify(incidentService,never())
                .recordIncident(any(IncidentAlertMessage.class));
    }
}