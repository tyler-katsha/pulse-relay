package com.tylers.pulseRelay.dto;


import java.time.Instant;

public record ErrorResponse(String message, String details, Instant now) {}
