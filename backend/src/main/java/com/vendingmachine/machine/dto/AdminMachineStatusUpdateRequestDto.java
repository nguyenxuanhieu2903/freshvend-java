package com.vendingmachine.machine.dto;

import com.vendingmachine.machine.entity.MachineStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class AdminMachineStatusUpdateRequestDto {

    @NotNull(message = "Trạng thái máy không được để trống.")
    private MachineStatus status;

    @Size(max = 500, message = "Thông báo trạng thái không được vượt quá 500 ký tự.")
    private String message;

    public AdminMachineStatusUpdateRequestDto() {
    }

    public AdminMachineStatusUpdateRequestDto(MachineStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    public MachineStatus getStatus() {
        return status;
    }

    public void setStatus(MachineStatus status) {
        this.status = status;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
