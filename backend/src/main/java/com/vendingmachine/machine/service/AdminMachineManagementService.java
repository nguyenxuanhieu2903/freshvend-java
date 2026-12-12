package com.vendingmachine.machine.service;

import com.vendingmachine.common.exception.BusinessException;
import com.vendingmachine.common.exception.ErrorCode;
import com.vendingmachine.machine.dto.AdminMachineStatusResponseDto;
import com.vendingmachine.machine.dto.AdminMachineStatusUpdateRequestDto;
import com.vendingmachine.machine.entity.Machine;
import com.vendingmachine.machine.entity.MachineStatus;
import com.vendingmachine.machine.repository.MachineRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AdminMachineManagementService {

    private static final Logger log = LoggerFactory.getLogger(AdminMachineManagementService.class);

    private final MachineRepository machineRepository;
    private final MachineStatusTransitionValidator transitionValidator;

    public AdminMachineManagementService(
            MachineRepository machineRepository,
            MachineStatusTransitionValidator transitionValidator) {
        this.machineRepository = machineRepository;
        this.transitionValidator = transitionValidator;
    }

    @Transactional(readOnly = true)
    public List<AdminMachineStatusResponseDto> listAllMachines() {
        return machineRepository.findAll().stream()
                .map(machine -> AdminMachineStatusResponseDto.fromEntity(machine, machine.getStatus()))
                .toList();
    }

    @Transactional
    public AdminMachineStatusResponseDto updateMachineStatus(
            String machineCode,
            AdminMachineStatusUpdateRequestDto request) {
        if (request == null || request.getStatus() == null) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_ERROR,
                    "Dữ liệu cập nhật trạng thái máy không hợp lệ.",
                    HttpStatus.BAD_REQUEST
            );
        }

        Machine machine = machineRepository.findByMachineCode(machineCode)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.MACHINE_NOT_FOUND,
                        "Không tìm thấy máy bán hàng với mã: " + machineCode,
                        HttpStatus.NOT_FOUND
                ));

        MachineStatus previousStatus = machine.getStatus();
        String normalizedMessage = transitionValidator.validateAndNormalizeMessage(
                previousStatus,
                request.getStatus(),
                request.getMessage()
        );

        machine.setStatus(request.getStatus());
        machine.setMessage(normalizedMessage);
        Machine saved = machineRepository.save(machine);

        log.info("Updated machine {} status: {} -> {} (message={})",
                saved.getMachineCode(), previousStatus, saved.getStatus(), saved.getMessage());

        return AdminMachineStatusResponseDto.fromEntity(saved, previousStatus);
    }
}
