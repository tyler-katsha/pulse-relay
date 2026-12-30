package com.tylers.pulseRelay.controller;

import com.tylers.pulseRelay.annotation.RateLimited;
import com.tylers.pulseRelay.dto.EventLogResponse;
import com.tylers.pulseRelay.dto.UserPrincipal;
import com.tylers.pulseRelay.exception.ResourceNotFoundException;
import com.tylers.pulseRelay.models.User;
import com.tylers.pulseRelay.service.EventService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/dlq")
@RequiredArgsConstructor
public class DlqController {

    private final EventService eventService;

    @RateLimited(capacity = 200,tokens = 200,unit = ChronoUnit.MINUTES)
    @GetMapping
    public ResponseEntity<List<EventLogResponse>> getFailedEvents(@AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(eventService.getFailedEvents(user.getPublicId()));
    }

    @RateLimited(capacity = 200,tokens = 200,unit = ChronoUnit.MINUTES)
    @PostMapping("/{eventId}/replay")
    public ResponseEntity<Void> replayEvent(@AuthenticationPrincipal UserPrincipal user, @PathVariable UUID eventId) throws ResourceNotFoundException {
        eventService.replayEvent(user.getPublicId(), eventId);
        return ResponseEntity.accepted().build();
    }

    @RateLimited(capacity = 200,tokens = 200,unit = ChronoUnit.MINUTES)
    @PostMapping("/replay-all")
    public ResponseEntity<Map<String,Integer>> replayAll(@AuthenticationPrincipal UserPrincipal user) {
        int count = eventService.replayAllEvent(user.getPublicId());
        return ResponseEntity.accepted().body(Map.of("replayed", count));
    }
}
