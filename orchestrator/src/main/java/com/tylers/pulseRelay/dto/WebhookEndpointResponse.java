package com.tylers.pulseRelay.dto;

import com.tylers.pulseRelay.models.WebhookEndpoint;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.time.Instant;
import java.util.UUID;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record WebhookEndpointResponse(
        UUID publicId,
        UUID tenantId,
        String targetUrl,
        String signingSecret,
        boolean active,
        Instant createdAt
) {

    public static WebhookEndpointResponse from(WebhookEndpoint endpoint) {
        return new WebhookEndpointResponse(
                endpoint.getPublicId(),
                endpoint.getTenantId(),
                endpoint.getTargetUrl(),
                endpoint.getSigningSecret(),
                endpoint.isActive(),
                endpoint.getCreatedAt()
        );
    }
}
