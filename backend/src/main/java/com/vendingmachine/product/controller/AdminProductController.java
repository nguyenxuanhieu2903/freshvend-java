package com.vendingmachine.product.controller;

import com.vendingmachine.common.ApiResponse;
import com.vendingmachine.product.dto.AdminProductInventoryResponseDto;
import com.vendingmachine.product.dto.AdminProductRestockRequestDto;
import com.vendingmachine.product.dto.AdminProductUpdateRequestDto;
import com.vendingmachine.product.service.AdminProductInventoryService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/products")
public class AdminProductController {

    private final AdminProductInventoryService adminProductInventoryService;

    public AdminProductController(AdminProductInventoryService adminProductInventoryService) {
        this.adminProductInventoryService = adminProductInventoryService;
    }

    @PostMapping("/{productId}/restock")
    public ResponseEntity<ApiResponse<AdminProductInventoryResponseDto>> restockProduct(
            @PathVariable UUID productId,
            @Valid @RequestBody AdminProductRestockRequestDto request) {
        AdminProductInventoryResponseDto updated = adminProductInventoryService.restockProduct(productId, request);
        return ResponseEntity.ok(ApiResponse.of(updated));
    }

    @PatchMapping("/{productId}")
    public ResponseEntity<ApiResponse<AdminProductInventoryResponseDto>> updateProduct(
            @PathVariable UUID productId,
            @Valid @RequestBody AdminProductUpdateRequestDto request) {
        AdminProductInventoryResponseDto updated = adminProductInventoryService.updateProduct(productId, request);
        return ResponseEntity.ok(ApiResponse.of(updated));
    }
}
