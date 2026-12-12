package com.vendingmachine.admin.dto;

import com.vendingmachine.product.dto.MachineSlotHealthSummaryDto;

import java.time.Instant;

public record AdminDashboardSummaryDto(
        String machineCode,
        OrderReconciliationKpiDto orderKpis,
        MachineSlotHealthSummaryDto inventoryHealth,
        Instant generatedAt
) {
}
