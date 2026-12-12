package com.vendingmachine.product.dto;

import java.util.UUID;

public record SlotStockHealthDto(
        UUID productId,
        Integer slotNumber,
        String productName,
        int stockQuantity,
        int reservedQuantity,
        int availableStock,
        boolean active,
        SlotStockLevel stockLevel
) {
}
