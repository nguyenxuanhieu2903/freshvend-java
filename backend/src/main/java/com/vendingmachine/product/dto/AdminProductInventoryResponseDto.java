package com.vendingmachine.product.dto;

import com.vendingmachine.product.entity.Product;

import java.time.Instant;
import java.util.UUID;

public record AdminProductInventoryResponseDto(
        UUID productId,
        String machineCode,
        String name,
        Integer slotNumber,
        Integer priceVnd,
        Integer stockQuantity,
        Integer reservedQuantity,
        Integer availableStock,
        Boolean active,
        Instant updatedAt
) {
    public static AdminProductInventoryResponseDto fromEntity(Product product) {
        String machineCode = product.getMachine() != null ? product.getMachine().getMachineCode() : null;
        return new AdminProductInventoryResponseDto(
                product.getId(),
                machineCode,
                product.getName(),
                product.getSlotNumber(),
                product.getPriceVnd(),
                product.getStockQuantity(),
                product.getReservedQuantity(),
                product.getAvailableStock(),
                product.getIsActive(),
                product.getUpdatedAt()
        );
    }
}
