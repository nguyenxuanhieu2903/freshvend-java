package com.vendingmachine.machine.controller;

import com.vendingmachine.common.ApiResponse;
import com.vendingmachine.machine.dto.AdminMachineStatusResponseDto;
import com.vendingmachine.machine.dto.AdminMachineStatusUpdateRequestDto;
import com.vendingmachine.machine.service.AdminMachineManagementService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/machines")
public class AdminMachineController {

    private final AdminMachineManagementService adminMachineManagementService;

    public AdminMachineController(AdminMachineManagementService adminMachineManagementService) {
        this.adminMachineManagementService = adminMachineManagementService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<AdminMachineStatusResponseDto>>> listMachines() {
        return ResponseEntity.ok(ApiResponse.of(adminMachineManagementService.listAllMachines()));
    }

    @PatchMapping("/{machineCode}/status")
    public ResponseEntity<ApiResponse<AdminMachineStatusResponseDto>> updateMachineStatus(
            @PathVariable String machineCode,
            @Valid @RequestBody AdminMachineStatusUpdateRequestDto request) {
        AdminMachineStatusResponseDto updated = adminMachineManagementService.updateMachineStatus(machineCode, request);
        return ResponseEntity.ok(ApiResponse.of(updated));
    }
}
