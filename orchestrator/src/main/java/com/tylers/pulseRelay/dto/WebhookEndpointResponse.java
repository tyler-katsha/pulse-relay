package com.tylers.pulseRelay.dto;

import com.tylers.pulseRelay.models.WebhookEndpoint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.time.Instant;
import java.util.UUID;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record WebhookEndpointResponse(
        @NotNull(message = "publicId is required") UUID publicId,
        @NotNull(message = "tenantId is required") UUID tenantId,
        @NotBlank(message = "targetUrl is required") String targetUrl,
        @NotBlank(message = "signingSecret is required") String signingSecret,
        @NotNull(message = "active is required") Boolean active,
        @NotNull(message = "createdAt is required") @PastOrPresent(message = "Created 'createdAt' cannot be in the future") Instant createdAt
) {

    public static WebhookEndpointResponse from(WebhookEndpoint endpoint) {

        if(endpoint == null) return null;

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
