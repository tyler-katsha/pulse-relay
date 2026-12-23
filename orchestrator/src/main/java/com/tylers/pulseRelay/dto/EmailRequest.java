package com.tylers.pulseRelay.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record EmailRequest(
        @Email String email,
        @NotBlank String fullName,
        @NotBlank String token) {
}
