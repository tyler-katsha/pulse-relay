package com.tylers.pulseRelay.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Builder;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@Builder
public record AuthTokenResponse(
      @NotBlank(message = "accessToken is required") String accessToken,
      @NotBlank(message = "refreshToken is required")  String refreshToken,
      @NotBlank(message = "familyId is required")  String familyId
) {
}
