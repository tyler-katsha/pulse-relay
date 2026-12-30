package com.tylers.pulseRelay.controller;

import com.tylers.pulseRelay.dto.EventLogResponse;
import com.tylers.pulseRelay.dto.UserPrincipal;
import com.tylers.pulseRelay.enums.EventStatus;
import com.tylers.pulseRelay.models.EventLog;
import com.tylers.pulseRelay.models.WebhookEndpoint;
import com.tylers.pulseRelay.service.EventService;
import org.aspectj.lang.annotation.After;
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
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = DlqController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = OncePerRequestFilter.class
        ))
@ActiveProfiles("test")
@DisplayName("Dead-Letter Queue Controller Web Mvc Testing")
@AutoConfigureMockMvc(addFilters = false)
class DlqControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EventService eventService;

    @AfterEach
    void clearSecurityContext(){
        SecurityContextHolder.clearContext();
    }
    @DisplayName("Get Failed Events Successfully")
    @Test
    void getFailedEventsSuccessfully() throws Exception {

        UUID publicID = UUID.randomUUID();

        UserPrincipal mockPrincipal = new UserPrincipal(
                1L,
                publicID,
                "testuser@example.com",
                "password",
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );

        UsernamePasswordAuthenticationToken authToken
                = UsernamePasswordAuthenticationToken.authenticated(mockPrincipal,null,mockPrincipal.getAuthorities());

        SecurityContextHolder.getContext().setAuthentication(authToken);

        UUID endpointPublicId = UUID.randomUUID();
        WebhookEndpoint endpoint = WebhookEndpoint.builder()
                .publicId(endpointPublicId)
                .build();

        List<EventLogResponse> expectedValue = List.of(
                EventLogResponse.builder().tenantId(publicID).endpointId(endpointPublicId).status(EventStatus.FAILED).build(),
                EventLogResponse.builder().tenantId(publicID).endpointId(endpointPublicId).status(EventStatus.FAILED).build(),
                EventLogResponse.builder().tenantId(publicID).endpointId(endpointPublicId).status(EventStatus.FAILED).build(),
                EventLogResponse.builder().tenantId(publicID).endpointId(endpointPublicId).status(EventStatus.FAILED).build(),
                EventLogResponse.builder().tenantId(publicID).endpointId(endpointPublicId).status(EventStatus.FAILED).build()
        );

        when(eventService.getFailedEvents(publicID))
                .thenReturn(expectedValue);

        mockMvc.perform(get("/api/dlq")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$.[0].tenant_id").value(publicID.toString()))
                .andExpect(jsonPath("$.[0].status").value("FAILED"));

        verify(eventService,times(1))
                .getFailedEvents(mockPrincipal.getPublicId());
    }

    @DisplayName("Get Failed Events None")
    @Test
    void getFailedEventsNone() throws Exception{
        UUID publicID = UUID.randomUUID();

        UserPrincipal mockPrincipal = new UserPrincipal(
                1L,
                publicID,
                "testuser@example.com",
                "password",
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );

        UsernamePasswordAuthenticationToken authToken
                = UsernamePasswordAuthenticationToken.authenticated(mockPrincipal,null,mockPrincipal.getAuthorities());

        SecurityContextHolder.getContext().setAuthentication(authToken);

        when(eventService.getFailedEvents(publicID))
                .thenReturn(Collections.emptyList());

        mockMvc.perform(get("/api/dlq")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        verify(eventService,times(1))
                .getFailedEvents(mockPrincipal.getPublicId());
    }

    @DisplayName("Replay Event Successfully")
    @Test
    void replayEventSuccessfully() throws Exception{
        UUID eventID = UUID.randomUUID();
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

        mockMvc.perform(post("/api/dlq/{eventID}/replay",eventID)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isAccepted());

        verify(eventService,times(1))
                .replayEvent(mockPrincipal.getPublicId(),eventID);
    }

    @DisplayName("Replay All Successfully")
    @Test
    void replayAllSuccessfully() throws Exception {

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

        when(eventService.replayAllEvent(mockPrincipal.getPublicId()))
                .thenReturn(5);

        mockMvc.perform(post("/api/dlq/replay-all")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.replayed").value(5));

        verify(eventService,times(1))
                .replayAllEvent(mockPrincipal.getPublicId());

    }
}