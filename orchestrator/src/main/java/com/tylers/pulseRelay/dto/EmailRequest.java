package com.tylers.pulseRelay.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record EmailRequest(
        @NotBlank(message = "email is required") @Email String email,
        @NotBlank(message = "fullName is required") String fullName,
        @NotBlank(message = "token is required") String token
) {}
