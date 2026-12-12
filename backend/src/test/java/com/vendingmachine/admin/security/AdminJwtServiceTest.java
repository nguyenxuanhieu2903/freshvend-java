package com.vendingmachine.admin.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AdminJwtServiceTest {

    private static final String TEST_SECRET = "unit-test-admin-jwt-secret-key-at-least-32-chars";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void generateAndParseToken_roundTripsClaims() {
        AdminJwtService jwtService = new AdminJwtService(TEST_SECRET, 3600, new MockEnvironment().withProperty("spring.profiles.active", "test"), objectMapper);
        UUID adminId = UUID.randomUUID();

        String token = jwtService.generateToken(adminId, "opsadmin", 3);
        AdminJwtService.AdminTokenClaims claims = jwtService.parseAndValidateToken(token);

        assertThat(claims).isNotNull();
        assertThat(claims.getAdminId()).isEqualTo(adminId);
        assertThat(claims.getUsername()).isEqualTo("opsadmin");
        assertThat(claims.getTokenVersion()).isEqualTo(3);
    }

    @Test
    void parseAndValidateToken_rejectsTamperedAndExpiredTokens() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("test");
        AdminJwtService jwtService = new AdminJwtService(TEST_SECRET, 3600, env, objectMapper);
        String valid = jwtService.generateToken(UUID.randomUUID(), "opsadmin", 1);

        String tampered = valid.substring(0, valid.length() - 2) + "xx";
        assertThat(jwtService.parseAndValidateToken(tampered)).isNull();
        assertThat(jwtService.parseAndValidateToken("not.a.valid.jwt")).isNull();
        assertThat(jwtService.parseAndValidateToken("   ")).isNull();

        AdminJwtService expiredService = new AdminJwtService(TEST_SECRET, -10, env, objectMapper);
        String expired = expiredService.generateToken(UUID.randomUUID(), "opsadmin", 1);
        assertThat(jwtService.parseAndValidateToken(expired)).isNull();
    }

    @Test
    void constructor_rejectsForbiddenDefaultSecretInNonTestProfile() {
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");

        assertThatThrownBy(() -> new AdminJwtService(
                "vending-machine-prototype-super-secret-admin-key-2026", 3600, prodEnv, objectMapper))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Known insecure default JWT secret");
    }
}
