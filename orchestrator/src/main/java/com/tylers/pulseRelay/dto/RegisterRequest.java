package com.tylers.pulseRelay.dto;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "email is required") @Email String email,
        @NotBlank(message = "password is required") @Size(min=6,max=72) String password,
        @NotBlank(message = "fullName is required") @Size(max=100) String fullName
) {}
