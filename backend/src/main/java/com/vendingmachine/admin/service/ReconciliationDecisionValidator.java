package com.vendingmachine.admin.service;

import com.vendingmachine.admin.dto.ReconciliationDecisionRequestDto;
import com.vendingmachine.admin.dto.ValidatedReconciliationDecision;
import com.vendingmachine.common.exception.BusinessException;
import com.vendingmachine.common.exception.ErrorCode;
import com.vendingmachine.order.entity.OrderStatus;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
public class ReconciliationDecisionValidator {

    public static final int MIN_REASON_LENGTH = 5;

    private final ReconciliationReasonSanitizer reasonSanitizer;

    public ReconciliationDecisionValidator(ReconciliationReasonSanitizer reasonSanitizer) {
        this.reasonSanitizer = reasonSanitizer;
    }

    public ValidatedReconciliationDecision validate(OrderStatus currentStatus, ReconciliationDecisionRequestDto request) {
        if (currentStatus == null || !ReconciliationPolicySummary.RECONCILABLE_STATUSES.contains(currentStatus)) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_ERROR,
                    "Đơn hàng ở trạng thái " + currentStatus + " không thể thực hiện quyết định đối soát.",
                    HttpStatus.BAD_REQUEST
            );
        }

        if (request == null || request.getDecision() == null) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_ERROR,
                    "Quyết định đối soát không được để trống.",
                    HttpStatus.BAD_REQUEST
            );
        }

        String normalizedAction = request.getDecision().name();

        String sanitizedReason = reasonSanitizer.sanitize(request.getReason());
        if (sanitizedReason.length() < MIN_REASON_LENGTH) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_ERROR,
                    "Lý do đối soát phải có ít nhất " + MIN_REASON_LENGTH + " ký tự sau khi chuẩn hóa.",
                    HttpStatus.BAD_REQUEST
            );
        }

        String confirmationRef = reasonSanitizer.sanitizeOptionalReference(request.getConfirmationReference());
        return new ValidatedReconciliationDecision(normalizedAction, sanitizedReason, confirmationRef);
    }
}
