package com.tylers.pulseRelay.repository;

import com.tylers.pulseRelay.enums.Role;
import com.tylers.pulseRelay.exception.ResourceNotFoundException;
import com.tylers.pulseRelay.integration.PostgresTestcontainersConfig;
import com.tylers.pulseRelay.integration.TestcontainersConfig;
import com.tylers.pulseRelay.models.Incident;
import com.tylers.pulseRelay.models.User;
import com.tylers.pulseRelay.models.WebhookEndpoint;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Import(PostgresTestcontainersConfig.class)
@DisplayName("Incident Repository Testing")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class IncidentRepositoryTest {

    @Autowired
    private IncidentRepository incidentRepository;

    @Autowired
    private WebhookEndpointRepository webhookEndpointRepository;

    @Autowired
    private UserRepository userRepository;

    @DisplayName("Should find by tenant id and tenant id")
    @Test
    void shouldFindByIncidentIdAndTenantId(){
        UUID incidentID = UUID.randomUUID();

        User savedUser = userRepository.save(User.builder()
                .email("user@gmail.com")
                .password("password123")
                .fullName("James bond")
                .role(Role.USER)
                .enabled(true)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build());

        WebhookEndpoint savedWE = webhookEndpointRepository.save(WebhookEndpoint.builder()
                .publicId(UUID.randomUUID())
                .tenantId(savedUser.getPublicId())
                .targetUrl("https://test.com")
                .signingSecret("whsec_secretkey")
                .isActive(true)
                .createdAt(Instant.now())
                .build());

        incidentRepository.save(Incident.builder()
                .incidentId(incidentID)
                .endpointId(savedWE.getPublicId())
                .detectedAt(Instant.now())
                .resolved(false)
                .anomalyType("LATENCY_SPIKE")
                .severity("CRITICAL")
                .summary("Observed latency exceeded baseline")
                .zScore(1.2)
                .baselineMean(4.2)
                .observedValue(4.5)
                .build());

        Incident result = incidentRepository.findByIncidentIdAndTenantId(incidentID,savedUser.getPublicId())
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found: " + incidentID));


        assertNotNull(result);
        assertEquals(incidentID,result.getIncidentId());
        assertEquals("CRITICAL",result.getSeverity());
        assertFalse(result.isResolved());
        assertEquals(1.2,result.getZScore());
        assertEquals(4.2,result.getBaselineMean());
        assertEquals(4.5,result.getObservedValue());
        assertEquals("LATENCY_SPIKE",result.getAnomalyType());
        assertEquals("Observed latency exceeded baseline",result.getSummary());
    }

    @DisplayName("Should throw an RNF")
    @Test
    void shouldThrowAnRNF(){
        UUID incidentID = UUID.randomUUID();
        UUID tenantID = UUID.randomUUID();

        assertThrows(ResourceNotFoundException.class,
                () -> incidentRepository.findByIncidentIdAndTenantId(incidentID,tenantID)
                        .orElseThrow(() -> new ResourceNotFoundException("Incident not found: " + incidentID)));
    }

    @DisplayName("Should find all by tenant id and order by Detected at in descending order")
    @Test
    void shouldFindAllByTenantIdOrderByDetectedAtDesc(){
        UUID incidentID = UUID.randomUUID();

        User savedUser = userRepository.save(User.builder()
                .email("user@gmail.com")
                .password("password123")
                .fullName("James bond")
                .role(Role.USER)
                .enabled(true)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build());

        WebhookEndpoint savedWE = webhookEndpointRepository.save(WebhookEndpoint.builder()
                .publicId(UUID.randomUUID())
                .tenantId(savedUser.getPublicId())
                .targetUrl("https://test.com")
                .signingSecret("whsec_secretkey")
                .isActive(true)
                .createdAt(Instant.now())
                .build());

        incidentRepository.save(Incident.builder()
                .incidentId(incidentID)
                .endpointId(savedWE.getPublicId())
                .detectedAt(Instant.now())
                .resolved(false)
                .anomalyType("LATENCY_SPIKE")
                .severity("CRITICAL")
                .summary("Observed latency exceeded baseline")
                .zScore(1.2)
                .baselineMean(4.2)
                .observedValue(4.5)
                .build());

        List<Incident> result = incidentRepository.findAllByTenantIdOrderByDetectedAtDesc(savedUser.getPublicId());

        assertNotNull(result);

        assertEquals(1,result.size());

        Incident resLast = result.getLast();
        assertEquals(incidentID,resLast.getIncidentId());
        assertEquals("CRITICAL",resLast.getSeverity());
        assertFalse(resLast.isResolved());
        assertEquals(1.2,resLast.getZScore());
        assertEquals(4.2,resLast.getBaselineMean());
        assertEquals(4.5,resLast.getObservedValue());
        assertEquals("LATENCY_SPIKE",resLast.getAnomalyType());
        assertEquals("Observed latency exceeded baseline",resLast.getSummary());
    }

    @DisplayName("Should be find all by tenant id and order by Detected at in descending order [EMPTY]")
    @Test
    void shouldByEmptyFindAllByTenantIdOrderByDetectedAtDesc(){

        List<Incident> result = incidentRepository.findAllByTenantIdOrderByDetectedAtDesc(UUID.randomUUID());

        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

}