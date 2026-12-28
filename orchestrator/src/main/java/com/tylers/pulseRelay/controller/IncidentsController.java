package com.tylers.pulseRelay.controller;

import com.tylers.pulseRelay.dto.IncidentAlertMessage;
import com.tylers.pulseRelay.dto.UserPrincipal;
import com.tylers.pulseRelay.exception.ResourceNotFoundException;
import com.tylers.pulseRelay.models.User;
import com.tylers.pulseRelay.service.IncidentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/incidents")
@RequiredArgsConstructor
public class IncidentsController {

    private final IncidentService incidentService;

    @GetMapping
    public ResponseEntity<List<IncidentAlertMessage>> getIncidents(@AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(incidentService.getTenantIncidents(user.getPublicId()));
    }

    @PostMapping("/{incidentId}/resolve")
    public ResponseEntity<Void> resolveIncident(@AuthenticationPrincipal UserPrincipal user, @PathVariable UUID incidentId) throws ResourceNotFoundException {
        incidentService.resolveIncident(user.getPublicId(), incidentId);
        return ResponseEntity.noContent().build();
    }
}
