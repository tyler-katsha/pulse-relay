package com.tylers.pulseRelay.dto;

import jakarta.validation.constraints.NotNull;

public record ToggleEndpointRequest(
        @NotNull(message = "Active flag is required")
        Boolean active
) {
}
