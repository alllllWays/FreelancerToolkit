package com.freelancer.toolkit.auth;

import tools.jackson.databind.ObjectMapper;
import com.freelancer.toolkit.auth.dto.LoginRequest;
import com.freelancer.toolkit.auth.dto.RegisterRequest;
import com.freelancer.toolkit.auth.entity.User;
import com.freelancer.toolkit.auth.repository.UserRepository;
import com.freelancer.toolkit.auth.service.LoginAttemptService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LoginControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private LoginAttemptService loginAttemptService;

    private void registerUser(String email, String password, String name) throws Exception {
        RegisterRequest req = RegisterRequest.builder()
                .email(email).password(password).name(name).build();
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)));
    }

    @Test
    void login_success() throws Exception {
        registerUser("login-ok@example.com", "SecurePass123", "Login OK");

        LoginRequest req = LoginRequest.builder()
                .email("login-ok@example.com").password("SecurePass123").build();

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.access_token").isNotEmpty())
                .andExpect(jsonPath("$.data.refresh_token").isNotEmpty())
                .andExpect(jsonPath("$.data.expires_in").value(900))
                .andExpect(jsonPath("$.data.user.email").value("login-ok@example.com"));
    }

    @Test
    void login_wrongPassword_returns401() throws Exception {
        registerUser("login-bad@example.com", "SecurePass123", "Login Bad");

        LoginRequest req = LoginRequest.builder()
                .email("login-bad@example.com").password("WrongPassword1").build();

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    @Test
    void login_lockedAccount_returns423() throws Exception {
        registerUser("locked@example.com", "SecurePass123", "Locked User");

        // Simulate 5 failed attempts
        for (int i = 0; i < 5; i++) {
            loginAttemptService.recordFailure("locked@example.com");
        }

        LoginRequest req = LoginRequest.builder()
                .email("locked@example.com").password("SecurePass123").build();

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.code").value(423));
    }
}
