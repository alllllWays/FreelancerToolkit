package com.freelancer.toolkit.auth.service;

import com.freelancer.toolkit.auth.dto.LoginRequest;
import com.freelancer.toolkit.auth.dto.LoginResponse;
import com.freelancer.toolkit.auth.dto.RegisterRequest;
import com.freelancer.toolkit.auth.dto.RegisterResponse;
import com.freelancer.toolkit.auth.entity.RefreshToken;
import com.freelancer.toolkit.auth.entity.User;
import com.freelancer.toolkit.auth.exception.DuplicateEmailException;
import com.freelancer.toolkit.auth.repository.RefreshTokenRepository;
import com.freelancer.toolkit.auth.repository.UserRepository;
import com.freelancer.toolkit.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginAttemptService loginAttemptService;

    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new DuplicateEmailException(request.getEmail());
        }

        User user = User.builder()
                .email(request.getEmail())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .name(request.getName())
                .build();

        User saved = userRepository.save(user);

        return RegisterResponse.builder()
                .id(saved.getId())
                .email(saved.getEmail())
                .name(saved.getName())
                .build();
    }

    @Transactional
    public LoginResponse login(LoginRequest request) {
        String email = request.getEmail();

        // Check if account is locked due to too many failed attempts
        if (loginAttemptService.isLocked(email)) {
            throw new BusinessException(423, "Account is locked due to too many failed login attempts. Please try again later.");
        }

        User user = userRepository.findByEmail(email).orElse(null);

        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            loginAttemptService.recordFailure(email);
            throw new BusinessException(401, "Invalid email or password");
        }

        // Successful login - reset attempt counter
        loginAttemptService.resetAttempts(email);

        // Generate Access Token
        String accessToken = jwtService.generateAccessToken(user);

        // Generate Refresh Token (UUID) and store in database
        String refreshTokenValue = UUID.randomUUID().toString();
        RefreshToken refreshToken = RefreshToken.builder()
                .userId(user.getId())
                .token(refreshTokenValue)
                .expiresAt(OffsetDateTime.now().plusDays(7))
                .build();
        refreshTokenRepository.save(refreshToken);

        int expiresIn = (int) (jwtService.getAccessTokenExpirationMillis() / 1000);

        return LoginResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshTokenValue)
                .expiresIn(expiresIn)
                .user(LoginResponse.UserInfo.builder()
                        .id(user.getId())
                        .email(user.getEmail())
                        .name(user.getName())
                        .build())
                .build();
    }
}
