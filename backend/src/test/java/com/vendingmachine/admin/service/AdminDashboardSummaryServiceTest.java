package com.vendingmachine.admin.service;

import com.vendingmachine.admin.dto.AdminDashboardSummaryDto;
import com.vendingmachine.machine.entity.Machine;
import com.vendingmachine.machine.entity.MachineStatus;
import com.vendingmachine.order.entity.Order;
import com.vendingmachine.order.entity.OrderStatus;
import com.vendingmachine.order.repository.OrderRepository;
import com.vendingmachine.product.entity.Product;
import com.vendingmachine.product.repository.ProductRepository;
import com.vendingmachine.product.service.SlotStockHealthEvaluator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminDashboardSummaryServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private ProductRepository productRepository;

    private AdminDashboardSummaryService service;

    @BeforeEach
    void setUp() {
        service = new AdminDashboardSummaryService(
                orderRepository,
                productRepository,
                new SlotStockHealthEvaluator(),
                "VM001"
        );
    }

    @Test
    void getDashboardSummary_aggregatesOrderKpisAndSlotHealth() {
        Order completed1 = buildOrder(OrderStatus.COMPLETED, 8000);
        Order completed2 = buildOrder(OrderStatus.COMPLETED, 15000);
        Order needsRecon = buildOrder(OrderStatus.NEEDS_RECONCILIATION, 5000);
        Order failed = buildOrder(OrderStatus.DISPENSE_FAILED, 8000);
        Order pending = buildOrder(OrderStatus.PENDING_PAYMENT, 10000);

        when(orderRepository.findAll()).thenReturn(List.of(completed1, completed2, needsRecon, failed, pending));

        Machine machine = new Machine(UUID.randomUUID(), "VM001", "FreshVend 01", MachineStatus.ACTIVE, null);
        Product p1 = new Product(UUID.randomUUID(), machine, "Aquafina", null, null, 8000, 1, 5, 0, true);
        Product p2 = new Product(UUID.randomUUID(), machine, "Snack", null, null, 15000, 2, 1, 0, true);
        Product p3 = new Product(UUID.randomUUID(), machine, "Gum", null, null, 5000, 3, 0, 0, true);

        when(productRepository.findByMachineMachineCodeOrderBySlotNumberAsc("VM001")).thenReturn(List.of(p1, p2, p3));

        AdminDashboardSummaryDto summary = service.getDashboardSummary(null, 2);

        assertThat(summary.machineCode()).isEqualTo("VM001");
        assertThat(summary.orderKpis().totalOrders()).isEqualTo(5);
        assertThat(summary.orderKpis().completedOrders()).isEqualTo(2);
        assertThat(summary.orderKpis().needsReconciliationOrders()).isEqualTo(1);
        assertThat(summary.orderKpis().dispenseFailedOrders()).isEqualTo(1);
        assertThat(summary.orderKpis().pendingPaymentOrders()).isEqualTo(1);
        assertThat(summary.orderKpis().completedRevenueVnd()).isEqualTo(23000L);
        assertThat(summary.inventoryHealth().healthyCount()).isEqualTo(1);
        assertThat(summary.inventoryHealth().lowStockCount()).isEqualTo(1);
        assertThat(summary.inventoryHealth().outOfStockCount()).isEqualTo(1);
    }

    private Order buildOrder(OrderStatus status, int amountVnd) {
        Order order = new Order();
        order.setId(UUID.randomUUID());
        order.setStatus(status);
        order.setTotalAmountVnd(amountVnd);
        return order;
    }
}
