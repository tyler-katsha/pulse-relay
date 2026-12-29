package com.tylers.pulseRelay.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CacheResponse(
        @NotNull(message = "status is required") @Min(100) @Max(599) int status,
        @NotBlank(message = "contentType is required") String contentType,
        @NotNull(message = "body is required") byte[] body
){}
