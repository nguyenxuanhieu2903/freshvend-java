package com.vendingmachine.admin.dto;

import java.time.Instant;

public record ReconciliationAuditLogFilterDto(
        String adminUsername,
        String action,
        Instant from,
        Instant to
) {
    public static ReconciliationAuditLogFilterDto empty() {
        return new ReconciliationAuditLogFilterDto(null, null, null, null);
    }
}
