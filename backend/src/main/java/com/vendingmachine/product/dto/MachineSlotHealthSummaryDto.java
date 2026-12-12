package com.vendingmachine.product.dto;

import java.util.List;

public record MachineSlotHealthSummaryDto(
        String machineCode,
        int lowStockThreshold,
        int totalSlots,
        int healthyCount,
        int lowStockCount,
        int outOfStockCount,
        List<SlotStockHealthDto> slotsNeedingRestock
) {
}
