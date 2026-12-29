package com.tylers.pulseRelay.mapper;

import com.tylers.pulseRelay.dto.WebhookEndpointResponse;
import com.tylers.pulseRelay.models.WebhookEndpoint;
import org.springframework.stereotype.Component;

@Component
public class WebhookEndpointMapperImpl implements WebhookEndpointMapper{
    @Override
    public WebhookEndpointResponse toDto(WebhookEndpoint webhookEndpoint) {
        if(webhookEndpoint == null) return null;
        return WebhookEndpointResponse.from(webhookEndpoint);
    }
}
