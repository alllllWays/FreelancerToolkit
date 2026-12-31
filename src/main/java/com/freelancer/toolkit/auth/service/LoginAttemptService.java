package com.freelancer.toolkit.auth.service;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class LoginAttemptService {

    private static final int MAX_ATTEMPTS = 5;
    private static final long LOCK_DURATION_MS = 15 * 60 * 1000L;

    private final Map<String, AttemptInfo> attempts = new ConcurrentHashMap<>();

    public void recordFailure(String email) {
        attempts.compute(email, (key, info) -> {
            if (info == null || isLockExpired(info)) {
                return new AttemptInfo(1, null);
            }
            int count = info.failureCount() + 1;
            Instant lockedUntil = count >= MAX_ATTEMPTS ? Instant.now().plusMillis(LOCK_DURATION_MS) : null;
            return new AttemptInfo(count, lockedUntil);
        });
    }

    public void resetAttempts(String email) {
        attempts.remove(email);
    }

    public boolean isLocked(String email) {
        AttemptInfo info = attempts.get(email);
        if (info == null) {
            return false;
        }
        if (info.lockedUntil() != null && Instant.now().isBefore(info.lockedUntil())) {
            return true;
        }
        // Lock expired, clear it
        if (info.lockedUntil() != null) {
            attempts.remove(email);
        }
        return false;
    }

    private boolean isLockExpired(AttemptInfo info) {
        return info.lockedUntil() != null && Instant.now().isAfter(info.lockedUntil());
    }

    private record AttemptInfo(int failureCount, Instant lockedUntil) {}
}
