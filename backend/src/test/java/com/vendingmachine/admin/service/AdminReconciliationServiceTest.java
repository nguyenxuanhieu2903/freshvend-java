package com.vendingmachine.admin.service;

import com.vendingmachine.admin.dto.ReconciliationDecisionRequestDto;
import com.vendingmachine.admin.dto.ReconciliationDecisionRequestDto.ReconciliationDecision;
import com.vendingmachine.admin.dto.ReconciliationDecisionResponseDto;
import com.vendingmachine.admin.dto.ReconciliationOrderDetailDto;
import com.vendingmachine.admin.dto.ReconciliationOrderSummaryDto;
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
import com.vendingmachine.machine.entity.Machine;
import com.vendingmachine.order.entity.Order;
import com.vendingmachine.order.entity.OrderStatus;
import com.vendingmachine.order.repository.OrderRepository;
import com.vendingmachine.payment.entity.PaymentTransaction;
import com.vendingmachine.payment.entity.VerificationStatus;
import com.vendingmachine.payment.repository.PaymentTransactionRepository;
import com.vendingmachine.product.entity.Product;
import com.vendingmachine.product.service.InventoryReservationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminReconciliationServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private InventoryReservationService inventoryReservationService;

    @Mock
    private PaymentTransactionRepository paymentTransactionRepository;

    @Mock
    private DispenseCommandRepository dispenseCommandRepository;

    @Mock
    private DeviceEventRepository deviceEventRepository;

    @Mock
    private ReconciliationAuditLogRepository reconciliationAuditLogRepository;

    @InjectMocks
    private AdminReconciliationServiceImpl adminReconciliationService;

    private Machine machine;
    private Product product;
    private Order order1;
    private Order order2;
    private AdminUser adminUser;

    @BeforeEach
    void setUp() {
        machine = new Machine();
        machine.setId(UUID.randomUUID());
        machine.setMachineCode("VM001");
        machine.setName("Máy tầng 1");

        product = new Product();
        product.setId(UUID.randomUUID());
        product.setMachine(machine);
        product.setName("Nước suối Aqua 500ml");
        product.setSlotNumber(1);
        product.setPriceVnd(8000);
        product.setStockQuantity(5);
        product.setReservedQuantity(1);

        order1 = new Order();
        order1.setId(UUID.randomUUID());
        order1.setPublicOrderCode("VM001-20261212-0001");
        order1.setMachine(machine);
        order1.setProduct(product);
        order1.setQuantity(1);
        order1.setTotalAmountVnd(8000);
        order1.setTransferReference("VM0010001");
        order1.setStatus(OrderStatus.NEEDS_RECONCILIATION);
        order1.setReservationHeld(true);

        order2 = new Order();
        order2.setId(UUID.randomUUID());
        order2.setPublicOrderCode("VM001-20261212-0002");
        order2.setMachine(machine);
        order2.setProduct(product);
        order2.setQuantity(1);
        order2.setTotalAmountVnd(8000);
        order2.setTransferReference("VM0010002");
        order2.setStatus(OrderStatus.NEEDS_RECONCILIATION);
        order2.setReservationHeld(false);

        adminUser = new AdminUser();
        adminUser.setId(UUID.randomUUID());
        adminUser.setUsername("admin");
    }

    @Test
    @DisplayName("getOrdersForReconciliation: bỏ qua batch query khi trang rỗng và mặc định NEEDS_RECONCILIATION")
    void getOrdersForReconciliation_emptyPageSkipsBatchQueries() {
        Pageable pageable = PageRequest.of(0, 20);
        when(orderRepository.findByStatus(OrderStatus.NEEDS_RECONCILIATION, pageable))
                .thenReturn(Page.empty(pageable));

        Page<ReconciliationOrderSummaryDto> result =
                adminReconciliationService.getOrdersForReconciliation(null, "   ", pageable);

        assertThat(result).isEmpty();
        verify(orderRepository).findByStatus(OrderStatus.NEEDS_RECONCILIATION, pageable);
        verifyNoInteractions(dispenseCommandRepository, paymentTransactionRepository);
    }

    @Test
    @DisplayName("getOrdersForReconciliation: batch-load dispense command và verified payment một lần cho cả trang")
    void getOrdersForReconciliation_batchLoadsWithoutNPlusOne() {
        Pageable pageable = PageRequest.of(0, 20);
        Page<Order> orderPage = new PageImpl<>(List.of(order1, order2), pageable, 2);

        when(orderRepository.findByStatusAndPublicOrderCodeContainingIgnoreCase(
                OrderStatus.DISPENSE_FAILED, "VM001", pageable))
                .thenReturn(orderPage);

        DispenseCommand latestCmd = new DispenseCommand();
        latestCmd.setOrder(order1);
        latestCmd.setStatus("TIMEOUT");
        DispenseCommand olderCmd = new DispenseCommand();
        olderCmd.setOrder(order1);
        olderCmd.setStatus("PUBLISHED");

        when(dispenseCommandRepository.findByOrderIdInOrderByCreatedAtDesc(List.of(order1.getId(), order2.getId())))
                .thenReturn(List.of(latestCmd, olderCmd));
        when(paymentTransactionRepository.findOrderIdsByOrderIdInAndVerificationStatus(
                List.of(order1.getId(), order2.getId()), VerificationStatus.VERIFIED))
                .thenReturn(Set.of(order1.getId()));

        Page<ReconciliationOrderSummaryDto> result =
                adminReconciliationService.getOrdersForReconciliation(OrderStatus.DISPENSE_FAILED, "  VM001 ", pageable);

        assertThat(result.getContent()).hasSize(2);
        ReconciliationOrderSummaryDto first = result.getContent().get(0);
        assertThat(first.getOrderId()).isEqualTo(order1.getId());
        assertThat(first.isHasDispenseCommand()).isTrue();
        assertThat(first.getLatestDispenseStatus()).isEqualTo("TIMEOUT");
        assertThat(first.isPaymentVerified()).isTrue();
        assertThat(first.getIsReservationHeld()).isTrue();

        ReconciliationOrderSummaryDto second = result.getContent().get(1);
        assertThat(second.isHasDispenseCommand()).isFalse();
        assertThat(second.getLatestDispenseStatus()).isNull();
        assertThat(second.isPaymentVerified()).isFalse();

        verify(dispenseCommandRepository, times(1)).findByOrderIdInOrderByCreatedAtDesc(any());
        verify(paymentTransactionRepository, times(1)).findOrderIdsByOrderIdInAndVerificationStatus(any(), any());
        verify(paymentTransactionRepository, never()).findByOrderId(any());
    }

    @Test
    @DisplayName("getOrderDetailForReconciliation: validate null orderId và ném 404 khi không tìm thấy")
    void getOrderDetailForReconciliation_validationAndNotFound() {
        assertThatThrownBy(() -> adminReconciliationService.getOrderDetailForReconciliation(null))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.VALIDATION_ERROR));

        UUID missingId = UUID.randomUUID();
        when(orderRepository.findById(missingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> adminReconciliationService.getOrderDetailForReconciliation(missingId))
                .isInstanceOf(ResourceNotFoundException.class)
                .satisfies(ex -> assertThat(((ResourceNotFoundException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.ORDER_NOT_FOUND));
    }

    @Test
    @DisplayName("getOrderDetailForReconciliation: batch-load device events theo commandIds và map đầy đủ lịch sử")
    void getOrderDetailForReconciliation_batchLoadsDeviceEvents() {
        UUID orderId = order1.getId();
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order1));

        PaymentTransaction tx = new PaymentTransaction(
                UUID.randomUUID(), "SEPAY", "TX-999", order1, 8000,
                "VND", "INCOMING", "SUCCESS", "VM0010001", Instant.now(), Instant.now(), null,
                VerificationStatus.VERIFIED
        );
        when(paymentTransactionRepository.findByOrderId(orderId)).thenReturn(List.of(tx));

        UUID cmdId1 = UUID.randomUUID();
        UUID cmdId2 = UUID.randomUUID();
        DispenseCommand cmd1 = new DispenseCommand();
        cmd1.setCommandId(cmdId1);
        cmd1.setSlotNumber(1);
        cmd1.setStatus("TIMEOUT");
        cmd1.setAttemptCount(1);

        DispenseCommand cmd2 = new DispenseCommand();
        cmd2.setCommandId(cmdId2);
        cmd2.setSlotNumber(1);
        cmd2.setStatus("FAILED");
        cmd2.setAttemptCount(1);

        when(dispenseCommandRepository.findByOrderIdOrderByCreatedAtDesc(orderId)).thenReturn(List.of(cmd1, cmd2));

        DeviceEvent evt1 = new DeviceEvent();
        evt1.setEventId(UUID.randomUUID());
        evt1.setCommandId(cmdId1);
        evt1.setEventType("COMMAND_ACCEPTED");
        evt1.setSlotNumber(1);
        when(deviceEventRepository.findByCommandIdInOrderByCreatedAtAsc(List.of(cmdId1, cmdId2)))
                .thenReturn(List.of(evt1));

        ReconciliationAuditLog systemAudit = new ReconciliationAuditLog();
        systemAudit.setId(UUID.randomUUID());
        systemAudit.setAdminUser(null);
        systemAudit.setAction("STALE_TAG");
        systemAudit.setPreviousStatus(OrderStatus.PAID);
        systemAudit.setNewStatus(OrderStatus.NEEDS_RECONCILIATION);
        systemAudit.setReason("Auto tagged");
        when(reconciliationAuditLogRepository.findByOrderIdOrderByCreatedAtDesc(orderId))
                .thenReturn(List.of(systemAudit));

        ReconciliationOrderDetailDto detail = adminReconciliationService.getOrderDetailForReconciliation(orderId);

        assertThat(detail.getOrderId()).isEqualTo(orderId);
        assertThat(detail.getMachineCode()).isEqualTo("VM001");
        assertThat(detail.getProductName()).isEqualTo("Nước suối Aqua 500ml");
        assertThat(detail.getPaymentTransactions()).hasSize(1);
        assertThat(detail.getDispenseCommands()).hasSize(2);
        assertThat(detail.getDeviceEvents()).hasSize(1);
        assertThat(detail.getDeviceEvents().get(0).getEventType()).isEqualTo("COMMAND_ACCEPTED");
        assertThat(detail.getAuditLogs()).hasSize(1);
        assertThat(detail.getAuditLogs().get(0).getAdminUsername()).isEqualTo("SYSTEM");

        verify(deviceEventRepository, times(1)).findByCommandIdInOrderByCreatedAtAsc(List.of(cmdId1, cmdId2));
    }

    @Test
    @DisplayName("getOrderDetailForReconciliation: không gọi deviceEventRepository khi đơn chưa có lệnh nhả hàng")
    void getOrderDetailForReconciliation_skipsDeviceEventsWhenNoCommands() {
        UUID orderId = order2.getId();
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order2));
        when(paymentTransactionRepository.findByOrderId(orderId)).thenReturn(Collections.emptyList());
        when(dispenseCommandRepository.findByOrderIdOrderByCreatedAtDesc(orderId)).thenReturn(Collections.emptyList());
        when(reconciliationAuditLogRepository.findByOrderIdOrderByCreatedAtDesc(orderId)).thenReturn(Collections.emptyList());

        ReconciliationOrderDetailDto detail = adminReconciliationService.getOrderDetailForReconciliation(orderId);

        assertThat(detail.getDispenseCommands()).isEmpty();
        assertThat(detail.getDeviceEvents()).isEmpty();
        verifyNoInteractions(deviceEventRepository);
    }

    @Test
    @DisplayName("recordDecision: từ chối đơn đã kết thúc (COMPLETED/CANCELLED) với HTTP 409")
    void recordDecision_rejectsTerminalOrder() {
        order1.setStatus(OrderStatus.COMPLETED);
        when(orderRepository.findByIdForUpdate(order1.getId())).thenReturn(Optional.of(order1));

        ReconciliationDecisionRequestDto req = new ReconciliationDecisionRequestDto(
                ReconciliationDecision.INVESTIGATION_NOTE, "Kiểm tra", null);

        assertThatThrownBy(() -> adminReconciliationService.recordDecision(order1.getId(), req, adminUser))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getHttpStatus()).isEqualTo(HttpStatus.CONFLICT));

        verify(reconciliationAuditLogRepository, never()).save(any());
    }

    @Test
    @DisplayName("recordDecision: REFUND_CONFIRMED bắt buộc có confirmationReference")
    void recordDecision_refundConfirmedRequiresReference() {
        when(orderRepository.findByIdForUpdate(order1.getId())).thenReturn(Optional.of(order1));

        ReconciliationDecisionRequestDto req = new ReconciliationDecisionRequestDto(
                ReconciliationDecision.REFUND_CONFIRMED, "Đã hoàn tiền", "   ");

        assertThatThrownBy(() -> adminReconciliationService.recordDecision(order1.getId(), req, adminUser))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.VALIDATION_ERROR));

        verifyNoInteractions(inventoryReservationService);
    }

    @Test
    @DisplayName("recordDecision: REFUND_CONFIRMED hủy đơn, giải phóng giữ chỗ và lưu audit log")
    void recordDecision_refundConfirmedReleasesReservationAndSavesAudit() {
        when(orderRepository.findByIdForUpdate(order1.getId())).thenReturn(Optional.of(order1));
        when(inventoryReservationService.releaseReservation(order1, true, false)).thenReturn(true);
        when(reconciliationAuditLogRepository.save(any(ReconciliationAuditLog.class)))
                .thenAnswer(inv -> {
                    ReconciliationAuditLog log = inv.getArgument(0);
                    log.setId(UUID.randomUUID());
                    return log;
                });

        ReconciliationDecisionRequestDto req = new ReconciliationDecisionRequestDto(
                ReconciliationDecision.REFUND_CONFIRMED, "  Khách báo kẹt hàng  ", "  FT26345123  ");

        ReconciliationDecisionResponseDto res =
                adminReconciliationService.recordDecision(order1.getId(), req, adminUser);

        assertThat(order1.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(res.getPreviousStatus()).isEqualTo(OrderStatus.NEEDS_RECONCILIATION);
        assertThat(res.getCurrentStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(res.isReservationReleased()).isTrue();
        assertThat(res.getReason()).isEqualTo("Khách báo kẹt hàng");
        assertThat(res.getConfirmationReference()).isEqualTo("FT26345123");

        verify(inventoryReservationService).releaseReservation(order1, true, false);
        verify(orderRepository).save(order1);
        verify(reconciliationAuditLogRepository).save(any(ReconciliationAuditLog.class));
    }

    @Test
    @DisplayName("recordDecision: MANUAL_DISPENSE_APPROVED và REFUND_PENDING giữ trạng thái NEEDS_RECONCILIATION")
    void recordDecision_pendingDecisionsKeepNeedsReconciliation() {
        order1.setStatus(OrderStatus.DISPENSE_FAILED);
        when(orderRepository.findByIdForUpdate(order1.getId())).thenReturn(Optional.of(order1));
        when(reconciliationAuditLogRepository.save(any(ReconciliationAuditLog.class)))
                .thenAnswer(inv -> {
                    ReconciliationAuditLog log = inv.getArgument(0);
                    log.setId(UUID.randomUUID());
                    return log;
                });

        ReconciliationDecisionRequestDto req = new ReconciliationDecisionRequestDto(
                ReconciliationDecision.MANUAL_DISPENSE_APPROVED, "Nhả hàng bù cho khách", null);

        ReconciliationDecisionResponseDto res =
                adminReconciliationService.recordDecision(order1.getId(), req, adminUser);

        assertThat(res.getPreviousStatus()).isEqualTo(OrderStatus.DISPENSE_FAILED);
        assertThat(res.getCurrentStatus()).isEqualTo(OrderStatus.NEEDS_RECONCILIATION);
        assertThat(res.isReservationReleased()).isFalse();
        verifyNoInteractions(inventoryReservationService);
    }
}
