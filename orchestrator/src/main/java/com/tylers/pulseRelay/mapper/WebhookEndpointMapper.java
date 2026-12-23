package com.tylers.pulseRelay.mapper;

import com.tylers.pulseRelay.dto.WebhookEndpointResponse;
import com.tylers.pulseRelay.models.WebhookEndpoint;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface WebhookEndpointMapper {
    WebhookEndpointResponse toDto(WebhookEndpoint webhookEndpoint);
}
