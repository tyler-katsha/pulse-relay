package com.tylers.pulseRelay.service;

import com.tylers.pulseRelay.dto.CreateEndpointRequest;
import com.tylers.pulseRelay.dto.WebhookEndpointResponse;
import com.tylers.pulseRelay.exception.ResourceNotFoundException;
import com.tylers.pulseRelay.mapper.WebhookEndpointMapper;
import com.tylers.pulseRelay.models.WebhookEndpoint;
import com.tylers.pulseRelay.repository.WebhookEndpointRepository;
import com.tylers.pulseRelay.utils.HmacUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WebhookEndpointService {

    @Value("${algorithm.secret}")
    private String algorithm;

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
    public WebhookEndpointResponse createEndpoint(UUID tenantId, String targetUrl) throws NoSuchAlgorithmException {

        WebhookEndpoint endpoint = WebhookEndpoint.builder()
                .publicId(UUID.randomUUID())
                .tenantId(tenantId)
                .targetUrl(targetUrl)
                .signingSecret(HmacUtil.generateSignature(UUID.randomUUID().toString(), SecureRandom.getInstance(algorithm).toString()))
                .isActive(true)
                .createdAt(Instant.now())
                .build();

        WebhookEndpoint savedEndpoint = webhookEndpointRepository.save(endpoint);
        return webhookEndpointMapper.toDto(savedEndpoint);
    }

    public WebhookEndpointResponse setActive(UUID tenantId, UUID endpointPublicId, boolean isActive) throws ResourceNotFoundException {
        WebhookEndpoint endpoint = webhookEndpointRepository
                .findByPublicIdAndTenantId(endpointPublicId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Webhook endpoint not found: " + endpointPublicId));

        endpoint.setActive(isActive);
        WebhookEndpoint saved = webhookEndpointRepository.save(endpoint);
        return webhookEndpointMapper.toDto(saved);
    }
}
