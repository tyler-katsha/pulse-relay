package com.tylers.pulseRelay.dto;

import java.util.UUID;

public record AuthResponse(String accessToken, UUID userId,String email,String fullName,String role) {}
