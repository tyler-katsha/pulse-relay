package com.tylers.pulseRelay.controller;

import com.tylers.pulseRelay.annotation.RateLimited;
import com.tylers.pulseRelay.dto.CreateEndpointRequest;
import com.tylers.pulseRelay.dto.ToggleEndpointRequest;
import com.tylers.pulseRelay.dto.UserPrincipal;
import com.tylers.pulseRelay.dto.WebhookEndpointResponse;
import com.tylers.pulseRelay.exception.ResourceNotFoundException;
import com.tylers.pulseRelay.models.User;
import com.tylers.pulseRelay.service.WebhookEndpointService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.security.NoSuchAlgorithmException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/endpoints")
@RequiredArgsConstructor
public class WebhookEndpointController {

    private final WebhookEndpointService webhookEndpointService;

    @RateLimited(capacity = 200,tokens = 200,unit = ChronoUnit.MINUTES)
    @GetMapping
    public ResponseEntity<List<WebhookEndpointResponse>> getEndpoints(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(webhookEndpointService.getTenantEndpoints(principal.getPublicId()));
    }

    @RateLimited(capacity = 200,tokens = 200,unit = ChronoUnit.MINUTES)
    @PostMapping
    public ResponseEntity<WebhookEndpointResponse> createEndpoint(@AuthenticationPrincipal UserPrincipal principal, @Valid @RequestBody CreateEndpointRequest request) {
        // Service generates a random HMAC signing_secret (e.g., "whsec_" + 32 random hex bytes)
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(webhookEndpointService.createEndpoint(principal.getPublicId(),request.targetUrl()));
    }

    @RateLimited(capacity = 200,tokens = 200,unit = ChronoUnit.MINUTES)
    @PutMapping("/{publicId}")
    public ResponseEntity<WebhookEndpointResponse> toggleEndpoint(@AuthenticationPrincipal UserPrincipal principal,@PathVariable UUID publicId, @Valid @RequestBody ToggleEndpointRequest request) throws ResourceNotFoundException {
        return ResponseEntity.ok(webhookEndpointService.setActive(principal.getPublicId(),publicId,request.active()));
    }
}
