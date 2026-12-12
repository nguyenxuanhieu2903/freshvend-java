package com.vendingmachine.admin.service;

import com.vendingmachine.admin.dto.ReconciliationDecisionRequestDto;
import com.vendingmachine.admin.dto.ReconciliationDecisionResponseDto;
import com.vendingmachine.admin.dto.ReconciliationOrderDetailDto;
import com.vendingmachine.admin.dto.ReconciliationOrderSummaryDto;
import com.vendingmachine.admin.entity.AdminUser;
import com.vendingmachine.order.entity.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface AdminReconciliationService {

    Page<ReconciliationOrderSummaryDto> getOrdersForReconciliation(OrderStatus status, String orderCode, Pageable pageable);

    /**
     * Lists orders for the reconciliation dashboard.
     *
     * @param status       status to filter by; ignored when {@code allStatuses} is true.
     *                     When null and {@code allStatuses} is false, defaults to NEEDS_RECONCILIATION.
     * @param allStatuses  when true, orders of every status are returned (dashboard "ALL" filter)
     */
    Page<ReconciliationOrderSummaryDto> getOrdersForReconciliation(OrderStatus status, boolean allStatuses, String orderCode, Pageable pageable);

    ReconciliationOrderDetailDto getOrderDetailForReconciliation(UUID orderId);

    ReconciliationDecisionResponseDto recordDecision(UUID orderId, ReconciliationDecisionRequestDto request, AdminUser actor);
}
