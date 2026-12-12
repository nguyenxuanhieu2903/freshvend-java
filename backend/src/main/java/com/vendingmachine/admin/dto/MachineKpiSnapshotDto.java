package com.vendingmachine.admin.dto;

import com.vendingmachine.machine.entity.MachineStatus;

public record MachineKpiSnapshotDto(
        String machineCode,
        MachineStatus status,
        int totalSlots,
        int slotsNeedingRestock,
        boolean restockAlertActive
) {
}
