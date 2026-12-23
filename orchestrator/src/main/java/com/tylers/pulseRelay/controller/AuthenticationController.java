package com.tylers.pulseRelay.controller;

import com.tylers.pulseRelay.dto.*;
import com.tylers.pulseRelay.exception.ResourceNotFoundException;
import com.tylers.pulseRelay.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthenticationController {

    private final UserService userService;

    @PostMapping("/login")
    public ResponseEntity<AuthTokenResponse> login(@RequestBody LoginRequest request) throws ResourceNotFoundException {
        return ResponseEntity.ok(userService.login(request));
    }

    @PostMapping("/register")
    public ResponseEntity<Void> register(@RequestBody RegisterRequest request) {
        userService.register(request);

        return ResponseEntity.ok().build();
    }

    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(@RequestBody RefreshTokenRequest request){
        return ResponseEntity.ok(userService.refreshToken(request));
    }

    @GetMapping("/verify")
    public ResponseEntity<AuthTokenResponse> verify(@RequestParam("token") String token) throws ResourceNotFoundException {
        return ResponseEntity.ok(userService.verify(token));
    }

    @PostMapping("/resend-verification")
    public ResponseEntity<Map<String,String>> resendVerification(@Valid @RequestBody ResendVerificationRequest request) {
        userService.resendVerification(request.email());
        return ResponseEntity.ok(Map.of("message", "If an unverified account exists for that email, a new verification link has been sent."));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestParam("familyId") String familyId,@AuthenticationPrincipal UserPrincipal userPrincipal) {
        userService.logout(userPrincipal.getId(),familyId);
        return ResponseEntity.ok().build();
    }
}
