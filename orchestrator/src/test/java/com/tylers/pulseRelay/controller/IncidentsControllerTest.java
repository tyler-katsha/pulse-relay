package com.tylers.pulseRelay.controller;

import com.tylers.pulseRelay.dto.IncidentAlertMessage;
import com.tylers.pulseRelay.dto.UserPrincipal;
import com.tylers.pulseRelay.service.IncidentService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.filter.OncePerRequestFilter;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = IncidentsController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = OncePerRequestFilter.class
        ))
@ActiveProfiles("test")
@DisplayName("Incidents Controller Web Mvc Testing")
@AutoConfigureMockMvc(addFilters = false)
class IncidentsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private IncidentService incidentService;

    @AfterEach
    void clearSecurityContext(){
        SecurityContextHolder.clearContext();
    }

    @DisplayName("Get Incidents Successfully")
    @Test
    void getIncidentsSuccessfully() throws Exception {

        UUID tenantID = UUID.randomUUID();
        UserPrincipal mockPrincipal = new UserPrincipal(
                1L,
                tenantID,
                "testuser@example.com",
                "password",
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );

        UsernamePasswordAuthenticationToken authToken
                = UsernamePasswordAuthenticationToken.authenticated(mockPrincipal,null,mockPrincipal.getAuthorities());

        SecurityContextHolder.getContext().setAuthentication(authToken);

        List<IncidentAlertMessage> expectedValue = new ArrayList<>(List.of(
                IncidentAlertMessage.builder().endpointId(tenantID).resolved(false).build(),
                IncidentAlertMessage.builder().endpointId(tenantID).resolved(false).build(),
                IncidentAlertMessage.builder().endpointId(tenantID).resolved(false).build()
        ));

        when(incidentService.getTenantIncidents(tenantID))
                .thenReturn(expectedValue);

        mockMvc.perform(get("/api/incidents")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(expectedValue.size()));

        verify(incidentService,times(1))
                .getTenantIncidents(tenantID);
    }

    @DisplayName("Resolve Incident Successfully")
    @Test
    void resolveIncidentSuccessfully() throws Exception {

        UUID incidentID = UUID.randomUUID();

        UserPrincipal mockPrincipal = new UserPrincipal(
                1L,
                UUID.randomUUID(),
                "testuser@example.com",
                "password",
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );

        UsernamePasswordAuthenticationToken authToken
                = UsernamePasswordAuthenticationToken.authenticated(mockPrincipal,null,mockPrincipal.getAuthorities());

        SecurityContextHolder.getContext().setAuthentication(authToken);

        mockMvc.perform(post("/api/incidents/{incidentID}/resolve",incidentID)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());

        verify(incidentService,times(1))
                .resolveIncident(mockPrincipal.getPublicId(),incidentID);
    }
}