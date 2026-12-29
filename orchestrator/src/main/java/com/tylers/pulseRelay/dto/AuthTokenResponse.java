package com.tylers.pulseRelay.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Builder;

@Builder
public record AuthTokenResponse(
      @NotBlank(message = "accessToken is required") String accessToken,
      @NotBlank(message = "refreshToken is required")  String refreshToken,
      @NotBlank(message = "familyId is required")  String familyId
) {
}
