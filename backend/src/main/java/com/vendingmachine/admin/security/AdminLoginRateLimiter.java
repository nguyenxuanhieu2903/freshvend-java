package com.vendingmachine.admin.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class AdminLoginRateLimiter {

    private static final int DEFAULT_MAX_ATTEMPTS = 5;
    private static final long DEFAULT_LOCKOUT_SECONDS = 300L;

    private final int maxAttempts;
    private final Duration lockoutDuration;
    private final Clock clock;
    private final ConcurrentHashMap<String, AttemptRecord> attempts = new ConcurrentHashMap<>();

    @Autowired
    public AdminLoginRateLimiter(
            @Value("${app.admin.login.max-attempts:5}") int maxAttempts,
            @Value("${app.admin.login.lockout-seconds:300}") long lockoutSeconds) {
        this(maxAttempts, Duration.ofSeconds(lockoutSeconds), Clock.systemUTC());
    }

    public AdminLoginRateLimiter() {
        this(DEFAULT_MAX_ATTEMPTS, Duration.ofSeconds(DEFAULT_LOCKOUT_SECONDS), Clock.systemUTC());
    }

    public AdminLoginRateLimiter(int maxAttempts, Duration lockoutDuration, Clock clock) {
        this.maxAttempts = maxAttempts > 0 ? maxAttempts : DEFAULT_MAX_ATTEMPTS;
        this.lockoutDuration = lockoutDuration != null && !lockoutDuration.isNegative()
                ? lockoutDuration
                : Duration.ofSeconds(DEFAULT_LOCKOUT_SECONDS);
        this.clock = clock != null ? clock : Clock.systemUTC();
    }

    public boolean isBlocked(String username, String clientIp) {
        String key = buildKey(username, clientIp);
        AttemptRecord record = attempts.get(key);
        if (record == null || record.lockedUntil == null) {
            return false;
        }
        Instant now = clock.instant();
        if (!now.isBefore(record.lockedUntil)) {
            attempts.remove(key, record);
            return false;
        }
        return true;
    }

    public long getRemainingLockoutSeconds(String username, String clientIp) {
        String key = buildKey(username, clientIp);
        AttemptRecord record = attempts.get(key);
        if (record == null || record.lockedUntil == null) {
            return 0L;
        }
        Instant now = clock.instant();
        if (!now.isBefore(record.lockedUntil)) {
            attempts.remove(key, record);
            return 0L;
        }
        return Math.max(1L, Duration.between(now, record.lockedUntil).getSeconds());
    }

    public void recordFailure(String username, String clientIp) {
        String key = buildKey(username, clientIp);
        Instant now = clock.instant();
        attempts.compute(key, (k, existing) -> {
            if (existing == null || (existing.lockedUntil != null && !now.isBefore(existing.lockedUntil))) {
                int count = 1;
                Instant lockedUntil = count >= maxAttempts ? now.plus(lockoutDuration) : null;
                return new AttemptRecord(count, now, lockedUntil);
            }
            int count = existing.failedAttempts + 1;
            Instant lockedUntil = count >= maxAttempts ? now.plus(lockoutDuration) : existing.lockedUntil;
            return new AttemptRecord(count, now, lockedUntil);
        });
    }

    public void recordSuccess(String username, String clientIp) {
        attempts.remove(buildKey(username, clientIp));
    }

    public int getFailedAttemptCount(String username, String clientIp) {
        AttemptRecord record = attempts.get(buildKey(username, clientIp));
        return record != null ? record.failedAttempts : 0;
    }

    public int evictExpired() {
        Instant now = clock.instant();
        int before = attempts.size();
        attempts.entrySet().removeIf(entry -> {
            AttemptRecord record = entry.getValue();
            if (record.lockedUntil != null) {
                return !now.isBefore(record.lockedUntil);
            }
            return Duration.between(record.lastAttemptAt, now).compareTo(lockoutDuration) >= 0;
        });
        return Math.max(0, before - attempts.size());
    }

    public void reset() {
        attempts.clear();
    }

    private String buildKey(String username, String clientIp) {
        String normalizedUser = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        String normalizedIp = clientIp == null || clientIp.isBlank() ? "unknown" : clientIp.trim();
        return normalizedUser + "|" + normalizedIp;
    }

    private record AttemptRecord(int failedAttempts, Instant lastAttemptAt, Instant lockedUntil) {
    }
}
