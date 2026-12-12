package com.vendingmachine.admin.service;

import com.vendingmachine.admin.dto.ReconciliationDecisionRequestDto;
import com.vendingmachine.admin.dto.ValidatedReconciliationDecision;
import com.vendingmachine.common.exception.BusinessException;
import com.vendingmachine.order.entity.OrderStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReconciliationDecisionValidatorTest {

    private ReconciliationDecisionValidator validator;

    @BeforeEach
    void setUp() {
        validator = new ReconciliationDecisionValidator(new ReconciliationReasonSanitizer());
    }

    @Test
    void validate_normalizesActionAndSanitizesReason() {
        ReconciliationDecisionRequestDto request = new ReconciliationDecisionRequestDto();
        request.setDecision(ReconciliationDecisionRequestDto.ReconciliationDecision.REFUND_PENDING);
        request.setReason("  Khách   báo \u0000 kẹt   hàng  ");
        request.setConfirmationReference("  REF-001  ");

        ValidatedReconciliationDecision result = validator.validate(OrderStatus.NEEDS_RECONCILIATION, request);

        assertThat(result.normalizedAction()).isEqualTo("REFUND_PENDING");
        assertThat(result.sanitizedReason()).isEqualTo("Khách báo kẹt hàng");
        assertThat(result.normalizedConfirmationRef()).isEqualTo("REF-001");
    }

    @Test
    void validate_rejectsShortReasonAndInvalidStatus() {
        ReconciliationDecisionRequestDto shortReason = new ReconciliationDecisionRequestDto();
        shortReason.setDecision(ReconciliationDecisionRequestDto.ReconciliationDecision.REFUND_PENDING);
        shortReason.setReason("  ok  ");

        assertThatThrownBy(() -> validator.validate(OrderStatus.NEEDS_RECONCILIATION, shortReason))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("ít nhất 5 ký tự");

        ReconciliationDecisionRequestDto valid = new ReconciliationDecisionRequestDto();
        valid.setDecision(ReconciliationDecisionRequestDto.ReconciliationDecision.REFUND_CONFIRMED);
        valid.setReason("Hoàn tiền hợp lệ cho khách hàng");

        assertThatThrownBy(() -> validator.validate(OrderStatus.COMPLETED, valid))
                .isInstanceOf(BusinessException.class);
    }
}
