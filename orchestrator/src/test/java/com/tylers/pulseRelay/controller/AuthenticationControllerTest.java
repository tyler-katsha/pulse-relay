package com.tylers.pulseRelay.controller;

import com.tylers.pulseRelay.dto.*;
import com.tylers.pulseRelay.service.UserService;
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

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = AuthenticationController.class,
            excludeFilters = @ComponentScan.Filter(
                    type = FilterType.ASSIGNABLE_TYPE,
                    classes = OncePerRequestFilter.class
            ))
@ActiveProfiles("test")
@DisplayName("Authentication Controller Web Mvc Testing")
@AutoConfigureMockMvc(addFilters = false)
class AuthenticationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;


    @AfterEach
    void clearSecurityContext(){
        SecurityContextHolder.clearContext();
    }

    // /api/auth/register
    @DisplayName("Register Successfully")
    @Test
    void registerSuccessfully() throws Exception {
        RegisterRequest request = new RegisterRequest("johnDoe@gmail.com","password123","John Doe");
        String requestBody = JsonNodeFactory.instance.objectNode()
                .put("email",request.email())
                .put("password",request.password())
                .put("fullName",request.fullName())
                .toString();

        mockMvc.perform(post("/api/auth/register")
                        .content(requestBody)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());

        verify(userService,times(1)).register(request);
    }

    @DisplayName("Register 400 HTTP")
    @Test
    void register400() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .content("")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(userService);
    }

    // /api/auth/login
    @DisplayName("Login Successfully")
    @Test
    void loginSuccessfully() throws Exception {

        LoginRequest loginRequest = new LoginRequest("johnDoe@gmail.com","password123");
        String requestBody = JsonNodeFactory.instance.objectNode()
                .put("email",loginRequest.email())
                .put("password",loginRequest.password())
                .toString();

        AuthTokenResponse expectedValue = AuthTokenResponse.builder()
                .familyId(UUID.randomUUID().toString())
                .refreshToken(UUID.randomUUID().toString())
                .accessToken(UUID.randomUUID().toString())
                .build();

        when(userService.login(loginRequest))
                .thenReturn(expectedValue);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.access_token").value(expectedValue.accessToken()))
                .andExpect(jsonPath("$.family_id").value(expectedValue.familyId()))
                .andExpect(jsonPath("$.refresh_token").value(expectedValue.refreshToken()));
    }

    @DisplayName("Login 400 HTTP")
    @Test
    void login400() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .content("")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(userService);
    }

    // /api/auth/refresh
    @DisplayName("refresh Successfully")
    @Test
    void refreshSuccessfully() throws Exception {

        RefreshTokenRequest request = new RefreshTokenRequest(UUID.randomUUID().toString());
        String requestBody = JsonNodeFactory.instance.objectNode()
                .put("token",request.token())
                .toString();

        AuthTokenResponse expectedValue = AuthTokenResponse.builder()
                .familyId(UUID.randomUUID().toString())
                .refreshToken(UUID.randomUUID().toString())
                .accessToken(UUID.randomUUID().toString())
                .build();

        when(userService.refreshToken(request))
                .thenReturn(expectedValue);
        mockMvc.perform(post("/api/auth/refresh")
                        .content(requestBody)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.access_token").value(expectedValue.accessToken()))
                .andExpect(jsonPath("$.family_id").value(expectedValue.familyId()))
                .andExpect(jsonPath("$.refresh_token").value(expectedValue.refreshToken()));

    }

    @DisplayName("refresh 400 HTTP")
    @Test
    void refresh400() throws Exception {
        mockMvc.perform(post("/api/auth/refresh")
                        .content("")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(userService);
    }

    @DisplayName("Verify Successfully")
    @Test
    void verifySuccessfully() throws Exception {

        String token = UUID.randomUUID().toString();
        AuthTokenResponse expectedValue = AuthTokenResponse.builder()
                .familyId(UUID.randomUUID().toString())
                .refreshToken(UUID.randomUUID().toString())
                .accessToken(UUID.randomUUID().toString())
                .build();

        when(userService.verify(token))
                .thenReturn(expectedValue);

        mockMvc.perform(get("/api/auth/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .param("token",token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.access_token").value(expectedValue.accessToken()))
                .andExpect(jsonPath("$.family_id").value(expectedValue.familyId()))
                .andExpect(jsonPath("$.refresh_token").value(expectedValue.refreshToken()));
    }

    @DisplayName("Verify 400 HTTP")
    @Test
    void verify400() throws Exception{

        mockMvc.perform(get("/api/auth/verify")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(userService);
    }

    // /api/auth/resend-verification
    @DisplayName("Resend Verification Successfully")
    @Test
    void resendVerificationSuccessfully() throws Exception {

        String email = "test123@gmail.com";

        ResendVerificationRequest request = new ResendVerificationRequest(email);

        String requestBody = JsonNodeFactory.instance.objectNode()
                .put("email",email)
                .toString();
        Map<String,String> expectedValue = Map.of("message", "If an unverified account exists for that email, a new verification link has been sent.");


        mockMvc.perform(post("/api/auth/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(expectedValue.get("message")));

        verify(userService,times(1))
                .resendVerification(request.email());
    }

    @DisplayName("Resend Verification 400 HTTP")
    @Test
    void resendVerification400() throws Exception {

        mockMvc.perform(post("/api/auth/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(""))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(userService);
    }

    // api/auth/logout
    @DisplayName("Logout Successfully")
    @Test
    void logoutSuccessfully() throws Exception {

        UserPrincipal mockPrincipal = new UserPrincipal(
                1L,
                UUID.randomUUID(),
                "testuser@example.com",
                "password",
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );

        String familyID = UUID.randomUUID().toString();

        UsernamePasswordAuthenticationToken authToken
                = UsernamePasswordAuthenticationToken.authenticated(mockPrincipal,null,mockPrincipal.getAuthorities());

        SecurityContextHolder.getContext().setAuthentication(authToken);

        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .param("familyId",familyID))
                .andExpect(status().isOk());

        verify(userService,times(1))
                .logout(1L,familyID);
    }

    @DisplayName("Logout 400 HTTP")
    @Test
    void logout400() throws Exception {

        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(userService);
    }
}