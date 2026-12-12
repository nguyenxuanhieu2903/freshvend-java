package com.vendingmachine.machine.service;

import com.vendingmachine.common.exception.BusinessException;
import com.vendingmachine.machine.dto.AdminMachineStatusResponseDto;
import com.vendingmachine.machine.dto.AdminMachineStatusUpdateRequestDto;
import com.vendingmachine.machine.entity.Machine;
import com.vendingmachine.machine.entity.MachineStatus;
import com.vendingmachine.machine.repository.MachineRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminMachineManagementServiceTest {

    @Mock
    private MachineRepository machineRepository;

    private AdminMachineManagementService service;

    @BeforeEach
    void setUp() {
        service = new AdminMachineManagementService(machineRepository, new MachineStatusTransitionValidator());
    }

    @Test
    void updateMachineStatus_toMaintenanceRequiresMessageAndSucceeds() {
        Machine machine = new Machine(UUID.randomUUID(), "VM001", "FreshVend 01", MachineStatus.ACTIVE, null);
        when(machineRepository.findByMachineCode("VM001")).thenReturn(Optional.of(machine));
        when(machineRepository.save(any(Machine.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminMachineStatusResponseDto result = service.updateMachineStatus(
                "VM001",
                new AdminMachineStatusUpdateRequestDto(MachineStatus.MAINTENANCE, "Đang nạp hàng định kỳ")
        );

        assertThat(result.previousStatus()).isEqualTo(MachineStatus.ACTIVE);
        assertThat(result.currentStatus()).isEqualTo(MachineStatus.MAINTENANCE);
        assertThat(result.message()).isEqualTo("Đang nạp hàng định kỳ");
    }

    @Test
    void updateMachineStatus_toMaintenanceWithoutMessageThrows() {
        Machine machine = new Machine(UUID.randomUUID(), "VM001", "FreshVend 01", MachineStatus.ACTIVE, null);
        when(machineRepository.findByMachineCode("VM001")).thenReturn(Optional.of(machine));

        assertThatThrownBy(() -> service.updateMachineStatus(
                "VM001",
                new AdminMachineStatusUpdateRequestDto(MachineStatus.MAINTENANCE, "   ")
        )).isInstanceOf(BusinessException.class)
                .hasMessageContaining("thông báo bảo trì");
    }

    @Test
    void updateMachineStatus_fromMaintenanceToActiveSetsDefaultMessage() {
        Machine machine = new Machine(UUID.randomUUID(), "VM001", "FreshVend 01", MachineStatus.MAINTENANCE, "Bảo trì");
        when(machineRepository.findByMachineCode("VM001")).thenReturn(Optional.of(machine));
        when(machineRepository.save(any(Machine.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminMachineStatusResponseDto result = service.updateMachineStatus(
                "VM001",
                new AdminMachineStatusUpdateRequestDto(MachineStatus.ACTIVE, null)
        );

        assertThat(result.currentStatus()).isEqualTo(MachineStatus.ACTIVE);
        assertThat(result.message()).isEqualTo("Máy đang hoạt động bình thường.");
    }
}
