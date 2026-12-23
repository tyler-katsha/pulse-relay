package com.tylers.pulseRelay.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Builder;

@Builder
public record AuthTokenResponse(
      @NotBlank String accessToken,
      @NotBlank  String refreshToken,
      @NotBlank  String familyId
) {
}
