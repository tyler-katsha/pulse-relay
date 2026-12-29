package com.tylers.pulseRelay.service;

import com.tylers.pulseRelay.dto.WebhookEndpointResponse;
import com.tylers.pulseRelay.exception.ResourceNotFoundException;
import com.tylers.pulseRelay.mapper.WebhookEndpointMapper;
import com.tylers.pulseRelay.models.WebhookEndpoint;
import com.tylers.pulseRelay.repository.WebhookEndpointRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WebhookEndpointService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final WebhookEndpointRepository webhookEndpointRepository;
    private final WebhookEndpointMapper webhookEndpointMapper;

    @Transactional(readOnly = true)
    public List<WebhookEndpointResponse> getTenantEndpoints(UUID tenantId) {
        return webhookEndpointRepository
                .findByTenantIdOrderByCreatedAtDesc(tenantId)
                .stream()
                .map(webhookEndpointMapper::toDto)
                .toList();
    }

    @Transactional
    public WebhookEndpointResponse createEndpoint(UUID tenantId, String targetUrl) {

        if(tenantId == null || targetUrl == null || targetUrl.isBlank())
            throw new IllegalStateException("TenantID or publicID cannot be null");
        WebhookEndpoint endpoint = WebhookEndpoint.builder()
                .publicId(UUID.randomUUID())
                .tenantId(tenantId)
                .targetUrl(targetUrl)
                .signingSecret(generateSigningSecret())
                .isActive(true)
                .createdAt(Instant.now())
                .build();

        WebhookEndpoint savedEndpoint = webhookEndpointRepository.save(endpoint);
        return webhookEndpointMapper.toDto(savedEndpoint);
    }

    @Transactional
    public WebhookEndpointResponse setActive(UUID tenantId, UUID publicId, boolean isActive) throws ResourceNotFoundException {
        if(tenantId == null || publicId == null)
            throw new IllegalStateException("TenantID or publicID cannot be null");
        WebhookEndpoint endpoint = webhookEndpointRepository
                .findByPublicIdAndTenantId(publicId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Webhook endpoint not found: " + publicId));

        endpoint.setActive(isActive);
        WebhookEndpoint saved = webhookEndpointRepository.save(endpoint);
        return webhookEndpointMapper.toDto(saved);
    }

    private String generateSigningSecret() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return "whsec_" + HexFormat.of().formatHex(bytes);
    }
}