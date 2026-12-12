package com.vendingmachine.machine.dto;

import com.vendingmachine.machine.entity.Machine;
import com.vendingmachine.machine.entity.MachineStatus;

import java.time.Instant;
import java.util.UUID;

public record AdminMachineStatusResponseDto(
        UUID machineId,
        String machineCode,
        String name,
        MachineStatus previousStatus,
        MachineStatus currentStatus,
        String message,
        Instant updatedAt
) {
    public static AdminMachineStatusResponseDto fromEntity(Machine machine, MachineStatus previousStatus) {
        return new AdminMachineStatusResponseDto(
                machine.getId(),
                machine.getMachineCode(),
                machine.getName(),
                previousStatus,
                machine.getStatus(),
                machine.getMessage(),
                machine.getUpdatedAt()
        );
    }
}
