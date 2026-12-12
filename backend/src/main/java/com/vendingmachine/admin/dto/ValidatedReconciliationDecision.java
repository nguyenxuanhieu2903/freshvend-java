package com.vendingmachine.admin.dto;

public record ValidatedReconciliationDecision(
        String normalizedAction,
        String sanitizedReason,
        String normalizedConfirmationRef
) {
}
