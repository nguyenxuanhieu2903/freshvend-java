package com.vendingmachine.admin.controller;

import com.vendingmachine.admin.dto.ReconciliationDecisionRequestDto;
import com.vendingmachine.admin.dto.ReconciliationDecisionResponseDto;
import com.vendingmachine.admin.dto.ReconciliationOrderDetailDto;
import com.vendingmachine.admin.dto.ReconciliationOrderSummaryDto;
import com.vendingmachine.admin.entity.AdminUser;
import com.vendingmachine.admin.security.AdminAuthInterceptor;
import com.vendingmachine.admin.service.AdminReconciliationService;
import com.vendingmachine.common.exception.BusinessException;
import com.vendingmachine.common.exception.ErrorCode;
import com.vendingmachine.order.entity.OrderStatus;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Locale;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminReconciliationController {

    /** Dashboard filter value meaning "every order status". */
    static final String STATUS_ALL = "ALL";

    private final AdminReconciliationService adminReconciliationService;

    public AdminReconciliationController(AdminReconciliationService adminReconciliationService) {
        this.adminReconciliationService = adminReconciliationService;
    }

    @GetMapping("/reconciliation/orders")
    public ResponseEntity<Page<ReconciliationOrderSummaryDto>> getOrdersForReconciliation(
            @RequestParam(required = false, defaultValue = "0") int page,
            @RequestParam(required = false, defaultValue = "20") int size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String orderCode) {

        boolean allStatuses = status != null && STATUS_ALL.equalsIgnoreCase(status.trim());
        OrderStatus statusFilter = allStatuses ? null : parseStatus(status);

        PageRequest pageRequest = PageRequest.of(
                Math.max(0, page),
                Math.clamp(size, 1, 100),
                Sort.by(Sort.Direction.DESC, "createdAt")
        );
        Page<ReconciliationOrderSummaryDto> result =
                adminReconciliationService.getOrdersForReconciliation(statusFilter, allStatuses, orderCode, pageRequest);
        return ResponseEntity.ok(result);
    }

    private static OrderStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return OrderStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "Trạng thái lọc không hợp lệ: " + status, HttpStatus.BAD_REQUEST);
        }
    }

    @GetMapping("/reconciliation/orders/{orderId}")
    public ResponseEntity<ReconciliationOrderDetailDto> getOrderDetailForReconciliation(@PathVariable UUID orderId) {
        ReconciliationOrderDetailDto dto = adminReconciliationService.getOrderDetailForReconciliation(orderId);
        return ResponseEntity.ok(dto);
    }

    @PostMapping("/orders/{orderId}/reconciliation/decisions")
    public ResponseEntity<ReconciliationDecisionResponseDto> recordDecision(
            @PathVariable UUID orderId,
            @Valid @RequestBody ReconciliationDecisionRequestDto request,
            HttpServletRequest httpRequest) {

        AdminUser actor = (AdminUser) httpRequest.getAttribute(AdminAuthInterceptor.CURRENT_ADMIN_ATTR);
        ReconciliationDecisionResponseDto response = adminReconciliationService.recordDecision(orderId, request, actor);
        return ResponseEntity.ok(response);
    }
}
