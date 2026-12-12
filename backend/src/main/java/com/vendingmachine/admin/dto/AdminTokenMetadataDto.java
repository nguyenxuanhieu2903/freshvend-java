package com.vendingmachine.admin.dto;

import java.time.Instant;

public record AdminTokenMetadataDto(
        String subject,
        String adminId,
        int tokenVersion,
        Instant issuedAt,
        Instant expiresAt,
        long remainingSeconds,
        boolean expired
) {
}
