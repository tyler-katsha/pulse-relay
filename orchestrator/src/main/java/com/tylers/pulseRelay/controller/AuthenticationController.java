package com.tylers.pulseRelay.controller;

import com.tylers.pulseRelay.annotation.RateLimited;
import com.tylers.pulseRelay.dto.*;
import com.tylers.pulseRelay.exception.ResourceNotFoundException;
import com.tylers.pulseRelay.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Validated
public class AuthenticationController {

    private final UserService userService;

    @RateLimited(capacity = 5,tokens = 5,unit = ChronoUnit.MINUTES)
    @PostMapping("/login")
    public ResponseEntity<AuthTokenResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(userService.login(request));
    }

    @RateLimited(capacity = 5,tokens = 5,unit = ChronoUnit.MINUTES)
    @PostMapping("/register")
    public ResponseEntity<Void> register(@Valid @RequestBody RegisterRequest request) {
        userService.register(request);

        return ResponseEntity.ok()
                .build();
    }

    @RateLimited(capacity = 5,tokens = 5,unit = ChronoUnit.MINUTES)
    @PostMapping("/refresh")
    public ResponseEntity<AuthTokenResponse> refresh(@Valid @RequestBody RefreshTokenRequest request){
        return ResponseEntity.ok(userService.refreshToken(request));
    }

    @RateLimited(capacity = 5,tokens = 5,unit = ChronoUnit.MINUTES)
    @GetMapping("/verify")
    public ResponseEntity<AuthTokenResponse> verify(@RequestParam("token") String token) throws ResourceNotFoundException {
        return ResponseEntity.ok(userService.verify(token));
    }

    @RateLimited(capacity = 5,tokens = 5,unit = ChronoUnit.MINUTES)
    @PostMapping("/resend-verification")
    public ResponseEntity<Map<String,String>> resendVerification(@Valid @RequestBody ResendVerificationRequest request) {
        userService.resendVerification(request.email());
        return ResponseEntity.ok(Map.of("message", "If an unverified account exists for that email, a new verification link has been sent."));
    }

    @RateLimited(capacity = 5,tokens = 5,unit = ChronoUnit.MINUTES)
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestParam("familyId") String familyId,@AuthenticationPrincipal UserPrincipal userPrincipal) {
        userService.logout(userPrincipal.getId(),familyId);
        return ResponseEntity.ok().build();
    }
}
