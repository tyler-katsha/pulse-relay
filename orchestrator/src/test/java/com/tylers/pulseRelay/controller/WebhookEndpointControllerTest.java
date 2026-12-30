package com.tylers.pulseRelay.controller;

import com.tylers.pulseRelay.dto.CreateEndpointRequest;
import com.tylers.pulseRelay.dto.ToggleEndpointRequest;
import com.tylers.pulseRelay.dto.UserPrincipal;
import com.tylers.pulseRelay.dto.WebhookEndpointResponse;
import com.tylers.pulseRelay.models.WebhookEndpoint;
import com.tylers.pulseRelay.service.WebhookEndpointService;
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
import tools.jackson.databind.node.JsonNodeFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = WebhookEndpointController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = OncePerRequestFilter.class
        ))
@ActiveProfiles("test")
@DisplayName("Webhook Endpoint Controller Web Mvc Testing")
@AutoConfigureMockMvc(addFilters = false)
class WebhookEndpointControllerTest {

    @Autowired
    private MockMvc mockMvc;


    @MockitoBean
    private WebhookEndpointService webhookEndpointService;

    @AfterEach
    void clearSecurityContext(){
        SecurityContextHolder.clearContext();
    }

    @DisplayName("Get Endpoints Successfully")
    @Test
    void getEndpointsSuccessfully() throws Exception {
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

        List<WebhookEndpointResponse> expectedValue = new ArrayList<>(List.of(
                WebhookEndpointResponse.from(WebhookEndpoint.builder().publicId(mockPrincipal.getPublicId()).build()),
                WebhookEndpointResponse.from(WebhookEndpoint.builder().publicId(mockPrincipal.getPublicId()).build()),
                WebhookEndpointResponse.from(WebhookEndpoint.builder().publicId(mockPrincipal.getPublicId()).build()),
                WebhookEndpointResponse.from(WebhookEndpoint.builder().publicId(mockPrincipal.getPublicId()).build())
        ));
        when(webhookEndpointService.getTenantEndpoints(mockPrincipal.getPublicId())).thenReturn(expectedValue);

        mockMvc.perform(get("/api/endpoints")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4));

        verify(webhookEndpointService,times(1))
                .getTenantEndpoints(mockPrincipal.getPublicId());
    }

    @DisplayName("Create Endpoint Successfully")
    @Test
    void createEndpointSuccessfully() throws Exception {

        CreateEndpointRequest request =
                new CreateEndpointRequest("http://example.com");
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

        WebhookEndpointResponse expectedValue = WebhookEndpointResponse.from(WebhookEndpoint.builder()
                .publicId(mockPrincipal.getPublicId())
                .targetUrl(request.targetUrl())
                .build());

        String requestBody = JsonNodeFactory.instance.objectNode()
                .put("target_url",request.targetUrl())
                .toString();

        when(webhookEndpointService.createEndpoint(mockPrincipal.getPublicId(),request.targetUrl()))
                .thenReturn(expectedValue);

        mockMvc.perform(post("/api/endpoints")
                        .content(requestBody)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.public_id").value(expectedValue.publicId().toString()))
                .andExpect(jsonPath("$.target_url").value(expectedValue.targetUrl()));

        verify(webhookEndpointService,times(1))
                .createEndpoint(mockPrincipal.getPublicId(),request.targetUrl());
    }

    @DisplayName("Toggle Endpoint Successfully")
    @Test
    void toggleEndpointSuccessfully() throws Exception {

        ToggleEndpointRequest request =
                new ToggleEndpointRequest(true);

        UUID endpointID = UUID.randomUUID();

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

        WebhookEndpointResponse expectedValue = WebhookEndpointResponse.from(WebhookEndpoint.builder()
                .publicId(mockPrincipal.getPublicId())
                .isActive(request.active())
                .build());

        String requestBody = JsonNodeFactory.instance.objectNode()
                .put("active",request.active())
                .toString();

        when(webhookEndpointService.setActive(mockPrincipal.getPublicId(),endpointID,request.active()))
                .thenReturn(expectedValue);

        mockMvc.perform(put("/api/endpoints/{publicId}",endpointID)
                        .content(requestBody)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.public_id").value(expectedValue.publicId().toString()))
                .andExpect(jsonPath("$.active").value(expectedValue.active()));

        verify(webhookEndpointService,times(1))
                .setActive(mockPrincipal.getPublicId(),endpointID,request.active());
    }
}