package com.vendingmachine.admin.dto;

public record OrderReconciliationKpiDto(
        long totalOrders,
        long completedOrders,
        long needsReconciliationOrders,
        long dispenseFailedOrders,
        long pendingPaymentOrders,
        long completedRevenueVnd
) {
}
