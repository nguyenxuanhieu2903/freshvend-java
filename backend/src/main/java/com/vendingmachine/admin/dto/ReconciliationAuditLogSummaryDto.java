package com.vendingmachine.admin.dto;

import com.vendingmachine.admin.entity.ReconciliationAuditLog;
import com.vendingmachine.order.entity.OrderStatus;

import java.time.Instant;
import java.util.UUID;

public record ReconciliationAuditLogSummaryDto(
        UUID logId,
        UUID orderId,
        String publicOrderCode,
        String adminUsername,
        String action,
        OrderStatus previousStatus,
        OrderStatus newStatus,
        String reason,
        String confirmationReference,
        Instant createdAt
) {
    public static ReconciliationAuditLogSummaryDto fromEntity(ReconciliationAuditLog log) {
        UUID orderId = log.getOrder() != null ? log.getOrder().getId() : null;
        String orderCode = log.getOrder() != null ? log.getOrder().getPublicOrderCode() : null;
        String adminUsername = log.getAdminUser() != null ? log.getAdminUser().getUsername() : "SYSTEM";

        return new ReconciliationAuditLogSummaryDto(
                log.getId(),
                orderId,
                orderCode,
                adminUsername,
                log.getAction(),
                log.getPreviousStatus(),
                log.getNewStatus(),
                log.getReason(),
                log.getConfirmationReference(),
                log.getCreatedAt()
        );
    }
}
