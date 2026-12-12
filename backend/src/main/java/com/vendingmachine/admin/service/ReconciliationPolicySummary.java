package com.vendingmachine.admin.service;

import com.vendingmachine.order.entity.OrderStatus;

import java.util.EnumSet;
import java.util.Set;

public final class ReconciliationPolicySummary {

    public static final Set<String> ALLOWED_ACTIONS = Set.of(
            "REFUND",
            "DISPENSE_RETRY",
            "MARK_COMPLETED"
    );

    public static final Set<OrderStatus> RECONCILABLE_STATUSES = EnumSet.of(
            OrderStatus.NEEDS_RECONCILIATION,
            OrderStatus.DISPENSE_FAILED,
            OrderStatus.PAID,
            OrderStatus.DISPENSING
    );

    private ReconciliationPolicySummary() {
    }
}
