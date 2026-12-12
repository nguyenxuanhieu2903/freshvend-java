package com.vendingmachine.admin.security;

import com.vendingmachine.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AdminLoginRateLimiterAndPasswordPolicyTest {

    @Test
    void rateLimiter_blocksAfterMaxFailures_andUnblocksAfterLockout() {
        AtomicReference<Instant> current = new AtomicReference<>(Instant.parse("2026-12-12T09:00:00Z"));
        Clock mutableClock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return current.get();
            }
        };

        AdminLoginRateLimiter limiter = new AdminLoginRateLimiter(5, Duration.ofMinutes(5), mutableClock);

        for (int i = 0; i < 4; i++) {
            limiter.recordFailure("admin", "10.0.0.1");
            assertThat(limiter.isBlocked("admin", "10.0.0.1")).isFalse();
        }

        limiter.recordFailure("admin", "10.0.0.1");
        assertThat(limiter.isBlocked("admin", "10.0.0.1")).isTrue();
        assertThat(limiter.getRemainingLockoutSeconds("admin", "10.0.0.1")).isEqualTo(300L);
        assertThat(limiter.isBlocked("admin", "10.0.0.2")).isFalse();

        current.set(current.get().plusSeconds(301));
        assertThat(limiter.isBlocked("admin", "10.0.0.1")).isFalse();
        assertThat(limiter.getRemainingLockoutSeconds("admin", "10.0.0.1")).isZero();
    }

    @Test
    void rateLimiter_clearsAttemptsOnSuccess() {
        AdminLoginRateLimiter limiter = new AdminLoginRateLimiter(3, Duration.ofMinutes(5), Clock.systemUTC());
        limiter.recordFailure("admin", "127.0.0.1");
        limiter.recordFailure("admin", "127.0.0.1");
        assertThat(limiter.getFailedAttemptCount("admin", "127.0.0.1")).isEqualTo(2);

        limiter.recordSuccess("admin", "127.0.0.1");
        assertThat(limiter.getFailedAttemptCount("admin", "127.0.0.1")).isZero();
        assertThat(limiter.isBlocked("admin", "127.0.0.1")).isFalse();
    }

    @Test
    void passwordPolicyValidator_acceptsStrongPassword() {
        AdminPasswordPolicyValidator validator = new AdminPasswordPolicyValidator();
        AdminPasswordPolicyValidator.ValidationResult result = validator.validate("Admin@2026!");
        assertThat(result.valid()).isTrue();
        assertThat(result.violations()).isEmpty();
    }

    @Test
    void passwordPolicyValidator_rejectsWeakPasswords() {
        AdminPasswordPolicyValidator validator = new AdminPasswordPolicyValidator();

        AdminPasswordPolicyValidator.ValidationResult weak = validator.validate("abc 123");
        assertThat(weak.valid()).isFalse();
        assertThat(weak.violations()).hasSizeGreaterThanOrEqualTo(4);

        assertThatThrownBy(() -> validator.validateOrThrow("short"))
                .isInstanceOf(BusinessException.class);
    }
}
