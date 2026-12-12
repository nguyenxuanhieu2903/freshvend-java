package com.vendingmachine.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class ReconciliationDecisionRequestDto {

    public enum ReconciliationDecision {
        MANUAL_DISPENSE_APPROVED,
        REFUND_PENDING,
        REFUND_CONFIRMED,
        INVESTIGATION_NOTE
    }

    @NotNull(message = "Quyết định đối soát (decision) là bắt buộc.")
    private ReconciliationDecision decision;

    public static final int MAX_REASON_LENGTH = 2000;
    /** Matches reconciliation_audit_logs.confirmation_reference VARCHAR(100). */
    public static final int MAX_CONFIRMATION_REFERENCE_LENGTH = 100;

    @NotBlank(message = "Lý do đối soát (reason) là bắt buộc.")
    @Size(max = MAX_REASON_LENGTH, message = "Lý do đối soát không được vượt quá 2000 ký tự.")
    private String reason;

    @Size(max = MAX_CONFIRMATION_REFERENCE_LENGTH, message = "Mã tham chiếu hoàn tiền không được vượt quá 100 ký tự.")
    private String confirmationReference;

    public ReconciliationDecisionRequestDto() {
    }

    public ReconciliationDecisionRequestDto(ReconciliationDecision decision, String reason, String confirmationReference) {
        this.decision = decision;
        this.reason = reason;
        this.confirmationReference = confirmationReference;
    }

    public ReconciliationDecision getDecision() { return decision; }
    public void setDecision(ReconciliationDecision decision) { this.decision = decision; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public String getConfirmationReference() { return confirmationReference; }
    public void setConfirmationReference(String confirmationReference) { this.confirmationReference = confirmationReference; }
}
