package com.tylers.pulseRelay.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record CreateEndpointRequest(
        @NotBlank(message = "Target URL is required")
        @Pattern(regexp = "^https?://.+", message = "Target URL must start with http:// or https://")
        String targetUrl
) {
}
