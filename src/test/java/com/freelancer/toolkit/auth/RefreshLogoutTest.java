package com.freelancer.toolkit.auth;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.freelancer.toolkit.auth.dto.LoginRequest;
import com.freelancer.toolkit.auth.dto.LogoutRequest;
import com.freelancer.toolkit.auth.dto.RefreshRequest;
import com.freelancer.toolkit.auth.dto.RegisterRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RefreshLogoutTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String registerAndLogin(String email) throws Exception {
        RegisterRequest reg = RegisterRequest.builder()
                .email(email).password("SecurePass123").name("Test").build();
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(reg)));

        LoginRequest login = LoginRequest.builder()
                .email(email).password("SecurePass123").build();
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(body);
        return json.at("/data/refresh_token").asText();
    }

    @Test
    void refresh_success() throws Exception {
        String refreshToken = registerAndLogin("refresh-ok@example.com");

        RefreshRequest req = RefreshRequest.builder().refreshToken(refreshToken).build();
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.access_token").isNotEmpty())
                .andExpect(jsonPath("$.data.refresh_token").isNotEmpty())
                .andExpect(jsonPath("$.data.expires_in").value(900));
    }

    @Test
    void refresh_oldTokenRejected_afterRotation() throws Exception {
        String oldRefreshToken = registerAndLogin("refresh-rotate@example.com");

        RefreshRequest req = RefreshRequest.builder().refreshToken(oldRefreshToken).build();
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

        // Second use of old token should be rejected (401)
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void refresh_nonExistentToken_returns401() throws Exception {
        RefreshRequest req = RefreshRequest.builder().refreshToken("non-existent-token").build();
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void logout_thenRefreshFails() throws Exception {
        String refreshToken = registerAndLogin("logout-test@example.com");

        LogoutRequest logout = LogoutRequest.builder().refreshToken(refreshToken).build();
        mockMvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(logout)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        // Refresh after logout should fail (401 - revoked)
        RefreshRequest refresh = RefreshRequest.builder().refreshToken(refreshToken).build();
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refresh)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void logout_idempotent_doubleLogout_returns200() throws Exception {
        String refreshToken = registerAndLogin("logout-idem@example.com");

        LogoutRequest logout = LogoutRequest.builder().refreshToken(refreshToken).build();

        mockMvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(logout)))
                .andExpect(status().isOk());

        // Second logout should still return 200 (idempotent)
        mockMvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(logout)))
                .andExpect(status().isOk());
    }
}
