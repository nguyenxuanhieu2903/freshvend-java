package com.vendingmachine.product.service;

import com.vendingmachine.product.dto.MachineSlotHealthSummaryDto;
import com.vendingmachine.product.dto.SlotStockHealthDto;
import com.vendingmachine.product.dto.SlotStockLevel;
import com.vendingmachine.product.entity.Product;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Component
public class SlotStockHealthEvaluator {

    public static final int DEFAULT_LOW_STOCK_THRESHOLD = 2;

    public SlotStockLevel evaluateLevel(int availableStock, int lowStockThreshold) {
        int threshold = Math.max(1, lowStockThreshold);
        if (availableStock <= 0) {
            return SlotStockLevel.OUT_OF_STOCK;
        }
        if (availableStock <= threshold) {
            return SlotStockLevel.LOW_STOCK;
        }
        return SlotStockLevel.HEALTHY;
    }

    public SlotStockHealthDto evaluateSlot(Product product, int lowStockThreshold) {
        int stock = product.getStockQuantity() != null ? product.getStockQuantity() : 0;
        int reserved = product.getReservedQuantity() != null ? product.getReservedQuantity() : 0;
        int available = product.getAvailableStock();
        SlotStockLevel level = evaluateLevel(available, lowStockThreshold);

        return new SlotStockHealthDto(
                product.getId(),
                product.getSlotNumber(),
                product.getName(),
                stock,
                reserved,
                available,
                Boolean.TRUE.equals(product.getIsActive()),
                level
        );
    }

    public MachineSlotHealthSummaryDto summarizeMachine(String machineCode, List<Product> products) {
        return summarizeMachine(machineCode, products, DEFAULT_LOW_STOCK_THRESHOLD);
    }

    public MachineSlotHealthSummaryDto summarizeMachine(String machineCode, List<Product> products, int lowStockThreshold) {
        int threshold = Math.max(1, lowStockThreshold);
        List<Product> safeProducts = products != null ? products : List.of();

        int healthy = 0;
        int lowStock = 0;
        int outOfStock = 0;
        List<SlotStockHealthDto> needingRestock = new ArrayList<>();

        for (Product product : safeProducts) {
            SlotStockHealthDto slotHealth = evaluateSlot(product, threshold);
            switch (slotHealth.stockLevel()) {
                case HEALTHY -> healthy++;
                case LOW_STOCK -> {
                    lowStock++;
                    needingRestock.add(slotHealth);
                }
                case OUT_OF_STOCK -> {
                    outOfStock++;
                    needingRestock.add(slotHealth);
                }
            }
        }

        needingRestock.sort(Comparator.comparing(
                SlotStockHealthDto::slotNumber,
                Comparator.nullsLast(Comparator.naturalOrder())
        ));

        return new MachineSlotHealthSummaryDto(
                machineCode,
                threshold,
                safeProducts.size(),
                healthy,
                lowStock,
                outOfStock,
                List.copyOf(needingRestock)
        );
    }
}
