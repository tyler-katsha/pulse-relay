package com.tylers.pulseRelay.dto;


import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;

import java.time.Instant;

public record ErrorResponse(
        @NotBlank(message = "message is required") String message,
        @NotBlank(message = "details is required") String details,
        @NotNull(message = "now is required") @PastOrPresent(message = "Created 'now' cannot be in the future") Instant now
) {}
