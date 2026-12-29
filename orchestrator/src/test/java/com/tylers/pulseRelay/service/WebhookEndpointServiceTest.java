package com.tylers.pulseRelay.service;

import com.tylers.pulseRelay.dto.WebhookEndpointResponse;
import com.tylers.pulseRelay.exception.ResourceNotFoundException;
import com.tylers.pulseRelay.mapper.WebhookEndpointMapper;
import com.tylers.pulseRelay.models.WebhookEndpoint;
import com.tylers.pulseRelay.repository.WebhookEndpointRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Webhook Endpoint Service Testing")
class WebhookEndpointServiceTest {

    private final UUID tenantID = UUID.randomUUID();
    private final String targetURL = "https://example.com";
    private final UUID publicID = UUID.randomUUID();

    private final WebhookEndpoint endpoint = WebhookEndpoint.builder()
            .id(1L)
            .publicId(publicID)
            .tenantId(tenantID)
            .targetUrl(targetURL)
            .signingSecret("whsec_test_secret")
            .isActive(true)
            .createdAt(Instant.now())
            .build();

    @Spy
    private WebhookEndpointMapper webhookEndpointMapper = Mappers.getMapper(WebhookEndpointMapper.class);

    @Mock
    private WebhookEndpointRepository webhookEndpointRepository;
    @InjectMocks
    private WebhookEndpointService webhookEndpointService;

    @DisplayName("Get Tenant Endpoints Successfully")
    @Test
    void getTenantEndpointsSuccessfully(){
        List<WebhookEndpoint> webhooks = new ArrayList<>(List.of(
                WebhookEndpoint.builder().id(1L)
                        .tenantId(tenantID)
                        .signingSecret("whsec_secretKey")
                        .publicId(UUID.randomUUID())
                        .build(),
                WebhookEndpoint.builder().id(2L)
                        .tenantId(tenantID)
                        .signingSecret("whsec_secretKey")
                        .publicId(UUID.randomUUID())
                        .build(),
                WebhookEndpoint.builder().id(3L)
                        .tenantId(tenantID)
                        .signingSecret("whsec_secretKey")
                        .publicId(UUID.randomUUID())
                        .build(),
                WebhookEndpoint.builder().id(4L)
                        .tenantId(tenantID)
                        .signingSecret("whsec_secretKey")
                        .publicId(UUID.randomUUID())
                        .build()
        ));

        when(webhookEndpointRepository.findByTenantIdOrderByCreatedAtDesc(tenantID))
                .thenReturn(webhooks);

        List<WebhookEndpointResponse> res = webhookEndpointService.getTenantEndpoints(tenantID);

        assertEquals(4,res.size());
        verify(webhookEndpointRepository,times(1))
                .findByTenantIdOrderByCreatedAtDesc(tenantID);
        verify(webhookEndpointMapper,times(4))
                .toDto(any(WebhookEndpoint.class));
    }

    @DisplayName("Get Tenant Endpoints None")
    @Test
    void gentTenantEndpointsNone(){

        when(webhookEndpointRepository.findByTenantIdOrderByCreatedAtDesc(tenantID))
                .thenReturn(Collections.emptyList());

        List<WebhookEndpointResponse> res = webhookEndpointService.getTenantEndpoints(tenantID);

        assertEquals(0,res.size());
        verify(webhookEndpointRepository,times(1))
                .findByTenantIdOrderByCreatedAtDesc(tenantID);

        verifyNoInteractions(webhookEndpointMapper);
    }

    @DisplayName("Create Endpoint Successfully")
    @Test
    void createEndpointSuccessfully(){

        when(webhookEndpointRepository.save(any()))
                .thenReturn(endpoint);

        WebhookEndpointResponse res = webhookEndpointService.createEndpoint(tenantID,targetURL);

        verify(webhookEndpointRepository,times(1))
                .save(any(WebhookEndpoint.class));
        verify(webhookEndpointMapper,times(1))
                .toDto(any(WebhookEndpoint.class));

        assertEquals(tenantID,res.tenantId());
        assertTrue(res.active());
        assertEquals(targetURL,res.targetUrl());
        assertEquals("whsec_test_secret",res.signingSecret());
        assertEquals(publicID,res.publicId());

    }

    @DisplayName("Create Endpoint Null for targetURL throws ISE")
    @Test
    void createEndpointNullTargetURLThrowsISE(){
        assertThrows(IllegalStateException.class,
                () -> webhookEndpointService.createEndpoint(tenantID,null));
        verifyNoInteractions(webhookEndpointRepository,webhookEndpointMapper);
    }

    @DisplayName("Create Endpoint Blank for targetURL throws ISE")
    @Test
    void createEndpointBlankTargetURLThrowsISE(){
        assertThrows(IllegalStateException.class,
                () -> webhookEndpointService.createEndpoint(tenantID,""));
        verifyNoInteractions(webhookEndpointRepository,webhookEndpointMapper);

    }

    @DisplayName("Create Endpoint Null for TenantID throws ISE")
    @Test
    void createEndpointNullTenantIDThrowsISE(){
        assertThrows(IllegalStateException.class,
                () -> webhookEndpointService.createEndpoint(null,targetURL));
        verifyNoInteractions(webhookEndpointRepository,webhookEndpointMapper);
    }

    @DisplayName("Set Active Successfully")
    @Test
    void setActiveSuccessfully(){

        endpoint.setActive(false);
        when(webhookEndpointRepository.findByPublicIdAndTenantId(publicID,tenantID))
                .thenReturn(Optional.of(endpoint));
        when(webhookEndpointRepository.save(any(WebhookEndpoint.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        WebhookEndpointResponse res = webhookEndpointService.setActive(tenantID,publicID,true);

        ArgumentCaptor<WebhookEndpoint> endpointCaptor = ArgumentCaptor.captor();

        verify(webhookEndpointRepository,times(1))
                .findByPublicIdAndTenantId(publicID,tenantID);
        verify(webhookEndpointRepository,times(1))
                .save(endpointCaptor.capture());
        verify(webhookEndpointMapper,times(1))
                .toDto(endpoint);

        assertEquals(tenantID,res.tenantId());
        assertTrue(endpointCaptor.getValue().isActive());
        assertEquals(targetURL,res.targetUrl());
        assertEquals("whsec_test_secret",res.signingSecret());
        assertEquals(publicID,res.publicId());

    }

    @DisplayName("Set Active throws RNF")
    @Test
    void setActiveThrowsRNF(){

        when(webhookEndpointRepository.findByPublicIdAndTenantId(publicID,tenantID))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> webhookEndpointService.setActive(tenantID,publicID,true));

        verifyNoMoreInteractions(webhookEndpointRepository);
        verifyNoInteractions(webhookEndpointMapper);

    }

    @DisplayName("Set Active null for PublicID throws ISE")
    @Test
    void setActiveNullPublicIDThrowsISE(){

        assertThrows(IllegalStateException.class,
                () -> webhookEndpointService.setActive(null,publicID,true));

        verifyNoInteractions(webhookEndpointRepository,webhookEndpointMapper);
    }

    @DisplayName("Set Active null for TenantID throws ISE")
    @Test
    void setActiveNullTenantIDThrowsISE(){

        assertThrows(IllegalStateException.class,
                () -> webhookEndpointService.setActive(tenantID,null,true));

        verifyNoInteractions(webhookEndpointRepository,webhookEndpointMapper);
    }


}