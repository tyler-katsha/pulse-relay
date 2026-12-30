package com.tylers.pulseRelay.integration;

import com.tylers.pulseRelay.dto.LoginRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@ActiveProfiles("test")
@DisplayName("Authentication Flow Integration Tests")
class AuthenticationFlowIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @Test
    @DisplayName("Protected endpoint rejects unauthenticated request")
    void protectedEndpointRejectsAnonymousRequest() throws Exception {
        mockMvc.perform(post("/api/endpoints")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"target_url\":\"https://example.com/hook\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Login with invalid credentials returns 401/403")
    void loginWithUnknownUserFails() throws Exception {
        LoginRequest req = new LoginRequest("nobody@pulserelay.dev", "wrongpass");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(req)))
                .andExpect(status().is4xxClientError());
    }
}