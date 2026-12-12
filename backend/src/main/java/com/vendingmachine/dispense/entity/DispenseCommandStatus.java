package com.vendingmachine.dispense.entity;

import java.util.List;

public enum DispenseCommandStatus {
    PENDING,
    PUBLISHED,
    ACKNOWLEDGED,
    COMPLETED,
    FAILED,
    REJECTED,
    UNCERTAIN,
    TIMEOUT;

    public static final List<String> ACTIVE_STATUS_NAMES = List.of(
            PENDING.name(),
            PUBLISHED.name(),
            ACKNOWLEDGED.name()
    );

    public static boolean isActiveStatus(String status) {
        return PENDING.name().equals(status)
                || PUBLISHED.name().equals(status)
                || ACKNOWLEDGED.name().equals(status);
    }
}
