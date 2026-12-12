package com.vendingmachine.machine.service;

import com.vendingmachine.common.exception.BusinessException;
import com.vendingmachine.common.exception.ErrorCode;
import com.vendingmachine.machine.entity.MachineStatus;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class MachineStatusTransitionValidator {

    public String validateAndNormalizeMessage(MachineStatus currentStatus, MachineStatus targetStatus, String rawMessage) {
        if (targetStatus == null) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_ERROR,
                    "Trạng thái đích của máy không được để trống.",
                    HttpStatus.BAD_REQUEST
            );
        }

        String normalized = rawMessage != null ? rawMessage.trim() : null;
        if (normalized != null && normalized.isEmpty()) {
            normalized = null;
        }

        if (targetStatus == MachineStatus.MAINTENANCE && normalized == null) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_ERROR,
                    "Vui lòng cung cấp thông báo bảo trì khi chuyển máy sang trạng thái MAINTENANCE.",
                    HttpStatus.BAD_REQUEST
            );
        }

        if (targetStatus == MachineStatus.ACTIVE && currentStatus == MachineStatus.MAINTENANCE && normalized == null) {
            return "Máy đang hoạt động bình thường.";
        }

        return normalized;
    }
}
