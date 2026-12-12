package com.vendingmachine.admin.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendingmachine.admin.dto.AdminTokenMetadataDto;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AdminSecurityHeadersAndTokenInspectorTest {

    @Test
    void tokenInspector_extractsMetadataAndRemainingSeconds() {
        ObjectMapper mapper = new ObjectMapper();
        MockEnvironment env = new MockEnvironment().withProperty("spring.profiles.active", "test");
        AdminJwtService jwtService = new AdminJwtService(
                "unit_test_admin_jwt_secret_key_minimum_32_characters_long",
                3600,
                env,
                mapper
        );

        UUID adminId = UUID.randomUUID();
        String token = jwtService.generateToken(adminId, "superadmin", 3);

        AdminTokenMetadataInspector inspector = new AdminTokenMetadataInspector(mapper, Clock.systemUTC());
        Optional<AdminTokenMetadataDto> metadata = inspector.inspect(token);

        assertThat(metadata).isPresent();
        assertThat(metadata.get().subject()).isEqualTo("superadmin");
        assertThat(metadata.get().adminId()).isEqualTo(adminId.toString());
        assertThat(metadata.get().tokenVersion()).isEqualTo(3);
        assertThat(metadata.get().expired()).isFalse();
        assertThat(metadata.get().remainingSeconds()).isGreaterThan(3500L);
    }

    @Test
    void tokenInspector_detectsExpiredAndMalformedTokens() {
        ObjectMapper mapper = new ObjectMapper();
        MockEnvironment env = new MockEnvironment().withProperty("spring.profiles.active", "test");
        AdminJwtService jwtService = new AdminJwtService(
                "unit_test_admin_jwt_secret_key_minimum_32_characters_long",
                60,
                env,
                mapper
        );

        String token = jwtService.generateToken(UUID.randomUUID(), "admin", 1);
        Clock futureClock = Clock.fixed(Instant.now().plusSeconds(300), ZoneOffset.UTC);
        AdminTokenMetadataInspector inspector = new AdminTokenMetadataInspector(mapper, futureClock);

        assertThat(inspector.inspect(token)).isPresent()
                .get()
                .satisfies(meta -> {
                    assertThat(meta.expired()).isTrue();
                    assertThat(meta.remainingSeconds()).isZero();
                });

        assertThat(inspector.inspect("not-a-jwt")).isEmpty();
    }

    @Test
    void securityHeadersFilter_addsHeadersOnlyForAdminRoutes() throws Exception {
        AdminSecurityHeadersFilter filter = new AdminSecurityHeadersFilter();

        MockHttpServletRequest adminReq = new MockHttpServletRequest("GET", "/api/v1/admin/dashboard/summary");
        MockHttpServletResponse adminRes = new MockHttpServletResponse();
        filter.doFilter(adminReq, adminRes, new MockFilterChain());

        assertThat(adminRes.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(adminRes.getHeader("X-Frame-Options")).isEqualTo("DENY");
        assertThat(adminRes.getHeader("Cache-Control")).contains("no-store");

        MockHttpServletRequest publicReq = new MockHttpServletRequest("GET", "/api/v1/machines/VM001");
        MockHttpServletResponse publicRes = new MockHttpServletResponse();
        filter.doFilter(publicReq, publicRes, new MockFilterChain());

        assertThat(publicRes.getHeader("X-Frame-Options")).isNull();
    }
}
