package com.vendingmachine.admin.service;

import com.vendingmachine.admin.dto.*;
import com.vendingmachine.admin.entity.AdminUser;
import com.vendingmachine.admin.entity.ReconciliationAuditLog;
import com.vendingmachine.admin.repository.ReconciliationAuditLogRepository;
import com.vendingmachine.common.exception.BusinessException;
import com.vendingmachine.common.exception.ErrorCode;
import com.vendingmachine.common.exception.ResourceNotFoundException;
import com.vendingmachine.device.entity.DeviceEvent;
import com.vendingmachine.device.repository.DeviceEventRepository;
import com.vendingmachine.dispense.entity.DispenseCommand;
import com.vendingmachine.dispense.repository.DispenseCommandRepository;
import com.vendingmachine.order.entity.Order;
import com.vendingmachine.order.entity.OrderStatus;
import com.vendingmachine.order.repository.OrderRepository;
import com.vendingmachine.payment.entity.PaymentTransaction;
import com.vendingmachine.payment.entity.VerificationStatus;
import com.vendingmachine.payment.repository.PaymentTransactionRepository;
import com.vendingmachine.product.entity.Product;
import com.vendingmachine.product.service.InventoryReservationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class AdminReconciliationServiceImpl implements AdminReconciliationService {

    private static final Logger log = LoggerFactory.getLogger(AdminReconciliationServiceImpl.class);

    private final OrderRepository orderRepository;
    private final InventoryReservationService inventoryReservationService;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final DispenseCommandRepository dispenseCommandRepository;
    private final DeviceEventRepository deviceEventRepository;
    private final ReconciliationAuditLogRepository reconciliationAuditLogRepository;

    public AdminReconciliationServiceImpl(OrderRepository orderRepository,
                                         InventoryReservationService inventoryReservationService,
                                         PaymentTransactionRepository paymentTransactionRepository,
                                         DispenseCommandRepository dispenseCommandRepository,
                                         DeviceEventRepository deviceEventRepository,
                                         ReconciliationAuditLogRepository reconciliationAuditLogRepository) {
        this.orderRepository = orderRepository;
        this.inventoryReservationService = inventoryReservationService;
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.dispenseCommandRepository = dispenseCommandRepository;
        this.deviceEventRepository = deviceEventRepository;
        this.reconciliationAuditLogRepository = reconciliationAuditLogRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ReconciliationOrderSummaryDto> getOrdersForReconciliation(OrderStatus status, String orderCode, Pageable pageable) {
        return getOrdersForReconciliation(status, false, orderCode, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ReconciliationOrderSummaryDto> getOrdersForReconciliation(OrderStatus status, boolean allStatuses, String orderCode, Pageable pageable) {
        boolean hasOrderCode = orderCode != null && !orderCode.isBlank();
        String trimmedCode = hasOrderCode ? orderCode.trim() : null;

        Page<Order> orders;
        if (allStatuses) {
            orders = hasOrderCode
                    ? orderRepository.findByPublicOrderCodeContainingIgnoreCase(trimmedCode, pageable)
                    : orderRepository.findAll(pageable);
        } else {
            OrderStatus targetStatus = status != null ? status : OrderStatus.NEEDS_RECONCILIATION;
            orders = hasOrderCode
                    ? orderRepository.findByStatusAndPublicOrderCodeContainingIgnoreCase(targetStatus, trimmedCode, pageable)
                    : orderRepository.findByStatus(targetStatus, pageable);
        }

        if (orders.isEmpty()) {
            return orders.map(order -> mapToSummaryDto(order, null, false));
        }

        List<UUID> orderIds = orders.getContent().stream()
                .map(Order::getId)
                .toList();

        // Batch-load latest dispense command status per order to avoid N+1 queries
        Map<UUID, String> latestDispenseStatusByOrderId = new HashMap<>();
        for (DispenseCommand cmd : dispenseCommandRepository.findByOrderIdInOrderByCreatedAtDesc(orderIds)) {
            if (cmd.getOrder() != null) {
                latestDispenseStatusByOrderId.putIfAbsent(cmd.getOrder().getId(), cmd.getStatus());
            }
        }

        // Batch-load verified payment flags in a single lightweight projection query
        Set<UUID> verifiedOrderIds = paymentTransactionRepository.findOrderIdsByOrderIdInAndVerificationStatus(
                orderIds, VerificationStatus.VERIFIED);

        return orders.map(order -> mapToSummaryDto(
                order,
                latestDispenseStatusByOrderId.get(order.getId()),
                verifiedOrderIds.contains(order.getId())
        ));
    }

    @Override
    @Transactional(readOnly = true)
    public ReconciliationOrderDetailDto getOrderDetailForReconciliation(UUID orderId) {
        validateOrderId(orderId);

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.ORDER_NOT_FOUND, "Không tìm thấy đơn hàng."));

        ReconciliationOrderDetailDto dto = new ReconciliationOrderDetailDto();
        populateOrderHeader(dto, order);
        dto.setPaymentTransactions(loadPaymentTransactions(orderId));
        populateDispenseHistory(dto, orderId);
        dto.setAuditLogs(loadAuditLogs(orderId));
        return dto;
    }

    @Override
    @Transactional
    public ReconciliationDecisionResponseDto recordDecision(UUID orderId, ReconciliationDecisionRequestDto request, AdminUser actor) {
        validateOrderId(orderId);
        if (request == null || request.getDecision() == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Quyết định đối soát là bắt buộc.", HttpStatus.BAD_REQUEST);
        }
        if (request.getReason() == null || request.getReason().isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Lý do đối soát là bắt buộc.", HttpStatus.BAD_REQUEST);
        }

        // Lock order row for update
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.ORDER_NOT_FOUND, "Không tìm thấy đơn hàng."));

        OrderStatus previousStatus = order.getStatus();

        // Rule: Terminal orders (COMPLETED, CANCELLED) cannot be reconciled
        if (previousStatus == OrderStatus.COMPLETED || previousStatus == OrderStatus.CANCELLED) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "Không thể đối soát đơn hàng đã ở trạng thái kết thúc: " + previousStatus,
                    HttpStatus.CONFLICT);
        }

        // Rule: An order still awaiting payment has no money to refund and nothing to hand over.
        // Only investigation notes are allowed until the order leaves PENDING_PAYMENT.
        if (previousStatus == OrderStatus.PENDING_PAYMENT
                && request.getDecision() != ReconciliationDecisionRequestDto.ReconciliationDecision.INVESTIGATION_NOTE) {
            throw new BusinessException(ErrorCode.ORDER_NOT_PAID,
                    "Đơn hàng chưa được thanh toán, chỉ có thể ghi chú tra soát (INVESTIGATION_NOTE).",
                    HttpStatus.CONFLICT);
        }

        Instant now = Instant.now();
        boolean reservationReleased = false;
        String message;

        switch (request.getDecision()) {
            case REFUND_CONFIRMED -> {
                // Rule: Cannot confirm refund without valid bank confirmation reference proof
                String ref = request.getConfirmationReference();
                if (ref == null || ref.trim().isBlank()) {
                    throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                            "Quyết định REFUND_CONFIRMED bắt buộc phải có mã tham chiếu xác nhận chuyển khoản hoàn tiền (confirmationReference).",
                            HttpStatus.BAD_REQUEST);
                }

                order.setStatus(OrderStatus.CANCELLED);
                order.setUpdatedAt(now);

                // Inventory safety rule: Only release reservation IF this order actually currently holds it!
                reservationReleased = inventoryReservationService.releaseReservation(order, true, false);
                if (reservationReleased) {
                    log.info("Released reservation for order {} following confirmed refund", orderId);
                } else {
                    log.info("Order {} does not hold an active reservation (already released upon expiration or previous failure); skipping reservation decrement",
                            orderId);
                }
                orderRepository.save(order);
                message = reservationReleased
                        ? "Đã xác nhận hoàn tiền và giải phóng số lượng giữ chỗ thành công."
                        : "Đã xác nhận hoàn tiền thành công (đơn hàng trước đó đã được giải phóng giữ chỗ).";
            }
            case REFUND_PENDING -> {
                // Mark pending refund, keep reservation held for safety
                order.setStatus(OrderStatus.NEEDS_RECONCILIATION);
                order.setUpdatedAt(now);
                orderRepository.save(order);
                message = "Đã ghi nhận yêu cầu hoàn tiền đang chờ kế toán/ngân hàng xử lý.";
            }
            case MANUAL_DISPENSE_APPROVED -> {
                // Administrative approval recorded in audit trail; physical stock/reservation held
                order.setStatus(OrderStatus.NEEDS_RECONCILIATION);
                order.setUpdatedAt(now);
                orderRepository.save(order);
                message = "Đã phê duyệt quyết định nhả hàng bù trong hồ sơ đối soát.";
            }
            case INVESTIGATION_NOTE -> {
                order.setUpdatedAt(now);
                orderRepository.save(order);
                message = "Đã ghi chú tiến trình kiểm tra đối soát.";
            }
            default -> throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Quyết định không hợp lệ.", HttpStatus.BAD_REQUEST);
        }

        // Persist audit trail within same atomic transaction
        ReconciliationAuditLog auditLog = saveAuditLog(order, actor, request, previousStatus, now);

        log.info("RECONCILIATION_DECISION_RECORDED: orderId={}, decision={}, admin={}, prevStatus={}, newStatus={}, ref={}",
                orderId, request.getDecision(), actor != null ? actor.getUsername() : "UNKNOWN",
                previousStatus, order.getStatus(), request.getConfirmationReference());

        return new ReconciliationDecisionResponseDto(
                auditLog.getId(),
                order.getId(),
                order.getPublicOrderCode(),
                auditLog.getAction(),
                previousStatus,
                order.getStatus(),
                auditLog.getReason(),
                auditLog.getConfirmationReference(),
                reservationReleased,
                now,
                message
        );
    }

    private ReconciliationOrderSummaryDto mapToSummaryDto(Order order, String latestDispenseStatus, boolean paymentVerified) {
        ReconciliationOrderSummaryDto dto = new ReconciliationOrderSummaryDto();
        dto.setOrderId(order.getId());
        dto.setPublicOrderCode(order.getPublicOrderCode());
        dto.setStatus(order.getStatus());
        dto.setTotalAmountVnd(order.getTotalAmountVnd());
        dto.setQuantity(order.getQuantity());
        dto.setTransferReference(order.getTransferReference());
        dto.setPaidAt(order.getPaidAt());
        dto.setCreatedAt(order.getCreatedAt());
        dto.setUpdatedAt(order.getUpdatedAt());

        if (order.getMachine() != null) {
            dto.setMachineCode(order.getMachine().getMachineCode());
        }
        if (order.getProduct() != null) {
            dto.setProductName(order.getProduct().getName());
            dto.setSlotNumber(order.getProduct().getSlotNumber());
        }

        dto.setHasDispenseCommand(latestDispenseStatus != null);
        dto.setLatestDispenseStatus(latestDispenseStatus);
        dto.setPaymentVerified(paymentVerified);
        dto.setIsReservationHeld(order.isReservationHeld());

        return dto;
    }

    private void validateOrderId(UUID orderId) {
        if (orderId == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Mã đơn hàng không được để trống.", HttpStatus.BAD_REQUEST);
        }
    }

    private void populateOrderHeader(ReconciliationOrderDetailDto dto, Order order) {
        dto.setOrderId(order.getId());
        dto.setPublicOrderCode(order.getPublicOrderCode());
        dto.setStatus(order.getStatus());
        dto.setTotalAmountVnd(order.getTotalAmountVnd());
        dto.setQuantity(order.getQuantity());
        dto.setTransferReference(order.getTransferReference());
        dto.setPaymentExpiresAt(order.getPaymentExpiresAt());
        dto.setPaidAt(order.getPaidAt());
        dto.setDispensingStartedAt(order.getDispensingStartedAt());
        dto.setCompletedAt(order.getCompletedAt());
        dto.setCreatedAt(order.getCreatedAt());
        dto.setUpdatedAt(order.getUpdatedAt());
        dto.setIsReservationHeld(order.isReservationHeld());

        if (order.getMachine() != null) {
            dto.setMachineId(order.getMachine().getId());
            dto.setMachineCode(order.getMachine().getMachineCode());
            dto.setMachineName(order.getMachine().getName());
        }

        Product product = order.getProduct();
        if (product != null) {
            dto.setProductId(product.getId());
            dto.setProductName(product.getName());
            dto.setSlotNumber(product.getSlotNumber());
            dto.setCurrentStockQuantity(product.getStockQuantity());
            dto.setCurrentReservedQuantity(product.getReservedQuantity());
            dto.setUnitPriceVnd(product.getPriceVnd());
        }
    }

    private List<ReconciliationOrderDetailDto.ReconciliationPaymentTxDto> loadPaymentTransactions(UUID orderId) {
        return paymentTransactionRepository.findByOrderId(orderId)
                .stream()
                .map(tx -> new ReconciliationOrderDetailDto.ReconciliationPaymentTxDto(
                        tx.getId(),
                        tx.getProviderTransactionId(),
                        tx.getAmountVnd(),
                        tx.getTransferReference(),
                        tx.getVerificationStatus() != null ? tx.getVerificationStatus().name() : null,
                        tx.getTransactionStatus(),
                        tx.getReceivedAt(),
                        tx.getCreatedAt()
                ))
                .toList();
    }

    private void populateDispenseHistory(ReconciliationOrderDetailDto dto, UUID orderId) {
        List<DispenseCommand> commands = dispenseCommandRepository.findByOrderIdOrderByCreatedAtDesc(orderId);
        List<UUID> commandIds = commands.stream()
                .map(DispenseCommand::getCommandId)
                .toList();
        Map<UUID, List<DeviceEvent>> eventsByCommandId = commandIds.isEmpty()
                ? Collections.emptyMap()
                : deviceEventRepository.findByCommandIdInOrderByCreatedAtAsc(commandIds)
                        .stream()
                        .collect(Collectors.groupingBy(DeviceEvent::getCommandId));

        List<ReconciliationOrderDetailDto.ReconciliationDispenseCmdDto> cmdDtos = new ArrayList<>(commands.size());
        List<ReconciliationOrderDetailDto.ReconciliationDeviceEventDto> eventDtos = new ArrayList<>();

        for (DispenseCommand cmd : commands) {
            cmdDtos.add(new ReconciliationOrderDetailDto.ReconciliationDispenseCmdDto(
                    cmd.getCommandId(),
                    cmd.getSlotNumber(),
                    cmd.getStatus(),
                    cmd.getAttemptCount(),
                    cmd.getFailureCode(),
                    cmd.getFailureMessage(),
                    cmd.getPublishedAt(),
                    cmd.getAcknowledgedAt(),
                    cmd.getFinishedAt(),
                    cmd.getCreatedAt()
            ));

            for (DeviceEvent evt : eventsByCommandId.getOrDefault(cmd.getCommandId(), Collections.emptyList())) {
                eventDtos.add(new ReconciliationOrderDetailDto.ReconciliationDeviceEventDto(
                        evt.getEventId(),
                        evt.getCommandId(),
                        evt.getEventType(),
                        evt.getSlotNumber(),
                        evt.getCreatedAt()
                ));
            }
        }
        dto.setDispenseCommands(cmdDtos);
        dto.setDeviceEvents(eventDtos);
    }

    private List<ReconciliationOrderDetailDto.ReconciliationAuditRecordDto> loadAuditLogs(UUID orderId) {
        return reconciliationAuditLogRepository.findByOrderIdOrderByCreatedAtDesc(orderId)
                .stream()
                .map(audit -> new ReconciliationOrderDetailDto.ReconciliationAuditRecordDto(
                        audit.getId(),
                        audit.getAdminUser() != null ? audit.getAdminUser().getUsername() : "SYSTEM",
                        audit.getAction(),
                        audit.getPreviousStatus(),
                        audit.getNewStatus(),
                        audit.getReason(),
                        audit.getConfirmationReference(),
                        audit.getCreatedAt()
                ))
                .toList();
    }

    private ReconciliationAuditLog saveAuditLog(Order order, AdminUser actor, ReconciliationDecisionRequestDto request,
                                                OrderStatus previousStatus, Instant now) {
        ReconciliationAuditLog auditLog = new ReconciliationAuditLog();
        auditLog.setOrder(order);
        auditLog.setAdminUser(actor);
        auditLog.setAction(request.getDecision().name());
        auditLog.setPreviousStatus(previousStatus);
        auditLog.setNewStatus(order.getStatus());
        auditLog.setReason(request.getReason().trim());
        auditLog.setConfirmationReference(
                request.getConfirmationReference() != null ? request.getConfirmationReference().trim() : null);
        auditLog.setCreatedAt(now);
        return reconciliationAuditLogRepository.save(auditLog);
    }
}
