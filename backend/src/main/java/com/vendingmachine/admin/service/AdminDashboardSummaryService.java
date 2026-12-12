package com.vendingmachine.admin.service;

import com.vendingmachine.admin.dto.AdminDashboardSummaryDto;
import com.vendingmachine.admin.dto.OrderReconciliationKpiDto;
import com.vendingmachine.order.entity.Order;
import com.vendingmachine.order.entity.OrderStatus;
import com.vendingmachine.order.repository.OrderRepository;
import com.vendingmachine.product.dto.MachineSlotHealthSummaryDto;
import com.vendingmachine.product.entity.Product;
import com.vendingmachine.product.repository.ProductRepository;
import com.vendingmachine.product.service.SlotStockHealthEvaluator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class AdminDashboardSummaryService {

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final SlotStockHealthEvaluator slotStockHealthEvaluator;
    private final String defaultMachineCode;

    public AdminDashboardSummaryService(
            OrderRepository orderRepository,
            ProductRepository productRepository,
            SlotStockHealthEvaluator slotStockHealthEvaluator,
            @Value("${app.machine.default-id:VM001}") String defaultMachineCode) {
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.slotStockHealthEvaluator = slotStockHealthEvaluator;
        this.defaultMachineCode = defaultMachineCode;
    }

    public AdminDashboardSummaryDto getDashboardSummary(String machineCode, Integer lowStockThreshold) {
        String effectiveMachineCode = (machineCode == null || machineCode.isBlank())
                ? defaultMachineCode
                : machineCode.trim();
        int threshold = (lowStockThreshold != null && lowStockThreshold > 0)
                ? lowStockThreshold
                : SlotStockHealthEvaluator.DEFAULT_LOW_STOCK_THRESHOLD;

        List<Order> allOrders = orderRepository.findAll();
        long completed = 0;
        long needsReconciliation = 0;
        long dispenseFailed = 0;
        long pendingPayment = 0;
        long completedRevenueVnd = 0;

        for (Order order : allOrders) {
            OrderStatus status = order.getStatus();
            if (status == OrderStatus.COMPLETED) {
                completed++;
                completedRevenueVnd += order.getTotalAmountVnd() != null ? order.getTotalAmountVnd() : 0L;
            } else if (status == OrderStatus.NEEDS_RECONCILIATION) {
                needsReconciliation++;
            } else if (status == OrderStatus.DISPENSE_FAILED) {
                dispenseFailed++;
            } else if (status == OrderStatus.PENDING_PAYMENT) {
                pendingPayment++;
            }
        }

        OrderReconciliationKpiDto orderKpis = new OrderReconciliationKpiDto(
                allOrders.size(),
                completed,
                needsReconciliation,
                dispenseFailed,
                pendingPayment,
                completedRevenueVnd
        );

        List<Product> products = productRepository.findByMachineMachineCodeOrderBySlotNumberAsc(effectiveMachineCode);
        MachineSlotHealthSummaryDto inventoryHealth = slotStockHealthEvaluator.summarizeMachine(
                effectiveMachineCode,
                products,
                threshold
        );

        return new AdminDashboardSummaryDto(
                effectiveMachineCode,
                orderKpis,
                inventoryHealth,
                Instant.now()
        );
    }
}
