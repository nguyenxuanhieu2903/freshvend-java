package com.vendingmachine.admin.security;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendingmachine.admin.dto.AdminTokenMetadataDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;

@Component
public class AdminTokenMetadataInspector {

    private final ObjectMapper objectMapper;
    private final Clock clock;

    @Autowired
    public AdminTokenMetadataInspector(ObjectMapper objectMapper) {
        this(objectMapper, Clock.systemUTC());
    }

    public AdminTokenMetadataInspector(ObjectMapper objectMapper, Clock clock) {
        this.objectMapper = objectMapper;
        this.clock = clock != null ? clock : Clock.systemUTC();
    }

    public Optional<AdminTokenMetadataDto> inspect(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String[] parts = token.trim().split("\\.");
        if (parts.length != 3) {
            return Optional.empty();
        }

        try {
            byte[] decoded = Base64.getUrlDecoder().decode(parts[1]);
            Map<String, Object> claims = objectMapper.readValue(
                    new String(decoded, StandardCharsets.UTF_8),
                    new TypeReference<>() {}
            );

            String subject = claims.get("sub") != null ? String.valueOf(claims.get("sub")) : null;
            String adminId = claims.get("adminId") != null ? String.valueOf(claims.get("adminId")) : null;
            int tokenVersion = claims.get("tokenVersion") instanceof Number n ? n.intValue() : 0;
            long iatSec = claims.get("iat") instanceof Number n ? n.longValue() : 0L;
            long expSec = claims.get("exp") instanceof Number n ? n.longValue() : 0L;

            Instant issuedAt = iatSec > 0 ? Instant.ofEpochSecond(iatSec) : null;
            Instant expiresAt = expSec > 0 ? Instant.ofEpochSecond(expSec) : null;
            long nowSec = clock.instant().getEpochSecond();
            long remaining = Math.max(0L, expSec - nowSec);
            boolean expired = expSec <= nowSec;

            return Optional.of(new AdminTokenMetadataDto(
                    subject,
                    adminId,
                    tokenVersion,
                    issuedAt,
                    expiresAt,
                    remaining,
                    expired
            ));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }
}
