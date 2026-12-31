package com.freelancer.toolkit.auth.service;

import com.freelancer.toolkit.auth.dto.*;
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

        if (loginAttemptService.isLocked(email)) {
            throw new BusinessException(423, "Account is locked due to too many failed login attempts. Please try again later.");
        }

        User user = userRepository.findByEmail(email).orElse(null);

        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            loginAttemptService.recordFailure(email);
            throw new BusinessException(401, "Invalid email or password");
        }

        loginAttemptService.resetAttempts(email);

        String accessToken = jwtService.generateAccessToken(user);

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

    @Transactional
    public RefreshResponse refresh(RefreshRequest request) {
        RefreshToken oldToken = refreshTokenRepository.findByToken(request.getRefreshToken())
                .orElse(null);

        // Token not found → 401
        if (oldToken == null) {
            throw new BusinessException(401, "Invalid refresh token");
        }

        // Token revoked → 401
        if (Boolean.TRUE.equals(oldToken.getRevoked())) {
            throw new BusinessException(401, "Refresh token has been revoked");
        }

        // Token expired → 401
        if (oldToken.getExpiresAt().isBefore(OffsetDateTime.now())) {
            throw new BusinessException(401, "Refresh token has expired");
        }

        // Revoke old token (rotation)
        oldToken.setRevoked(true);
        refreshTokenRepository.save(oldToken);

        // Look up the user
        User user = userRepository.findById(oldToken.getUserId())
                .orElseThrow(() -> new BusinessException(401, "User not found"));

        // Generate new access token
        String newAccessToken = jwtService.generateAccessToken(user);

        // Generate new refresh token (rotation)
        String newRefreshTokenValue = UUID.randomUUID().toString();
        RefreshToken newRefreshToken = RefreshToken.builder()
                .userId(user.getId())
                .token(newRefreshTokenValue)
                .expiresAt(OffsetDateTime.now().plusDays(7))
                .build();
        refreshTokenRepository.save(newRefreshToken);

        int expiresIn = (int) (jwtService.getAccessTokenExpirationMillis() / 1000);

        return RefreshResponse.builder()
                .accessToken(newAccessToken)
                .refreshToken(newRefreshTokenValue)
                .expiresIn(expiresIn)
                .build();
    }

    @Transactional
    public void logout(LogoutRequest request) {
        RefreshToken token = refreshTokenRepository.findByToken(request.getRefreshToken())
                .orElse(null);

        // Idempotent: if token doesn't exist or already revoked, still return 200
        if (token != null && !Boolean.TRUE.equals(token.getRevoked())) {
            token.setRevoked(true);
            refreshTokenRepository.save(token);
        }
    }
}
