package com.vendingmachine.product.service;

import com.vendingmachine.common.exception.BusinessException;
import com.vendingmachine.common.exception.ErrorCode;
import com.vendingmachine.product.dto.AdminProductInventoryResponseDto;
import com.vendingmachine.product.dto.AdminProductRestockRequestDto;
import com.vendingmachine.product.dto.AdminProductUpdateRequestDto;
import com.vendingmachine.product.entity.Product;
import com.vendingmachine.product.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class AdminProductInventoryService {

    private static final Logger log = LoggerFactory.getLogger(AdminProductInventoryService.class);
    private static final int MIN_PRICE_VND = 1000;

    private final ProductRepository productRepository;

    public AdminProductInventoryService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @Transactional
    public AdminProductInventoryResponseDto restockProduct(UUID productId, AdminProductRestockRequestDto request) {
        if (request == null || request.getAddedQuantity() == null || request.getAddedQuantity() <= 0) {
            throw new BusinessException(
                    ErrorCode.INVALID_QUANTITY,
                    "Số lượng nạp tồn kho phải lớn hơn 0.",
                    HttpStatus.BAD_REQUEST
            );
        }

        Product product = productRepository.findByIdForUpdate(productId)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.PRODUCT_NOT_FOUND,
                        "Không tìm thấy sản phẩm với mã: " + productId,
                        HttpStatus.NOT_FOUND
                ));

        int currentStock = product.getStockQuantity() != null ? product.getStockQuantity() : 0;
        int updatedStock = currentStock + request.getAddedQuantity();
        product.setStockQuantity(updatedStock);
        Product saved = productRepository.save(product);

        log.info("Restocked product {} (slot {}): {} -> {} (+{})",
                saved.getId(), saved.getSlotNumber(), currentStock, updatedStock, request.getAddedQuantity());

        return AdminProductInventoryResponseDto.fromEntity(saved);
    }

    @Transactional
    public AdminProductInventoryResponseDto updateProduct(UUID productId, AdminProductUpdateRequestDto request) {
        if (request == null || (request.getPriceVnd() == null && request.getStockQuantity() == null && request.getActive() == null)) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_ERROR,
                    "Cần cung cấp ít nhất một trường để cập nhật sản phẩm.",
                    HttpStatus.BAD_REQUEST
            );
        }

        Product product = productRepository.findByIdForUpdate(productId)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.PRODUCT_NOT_FOUND,
                        "Không tìm thấy sản phẩm với mã: " + productId,
                        HttpStatus.NOT_FOUND
                ));

        if (request.getPriceVnd() != null) {
            if (request.getPriceVnd() < MIN_PRICE_VND) {
                throw new BusinessException(
                        ErrorCode.VALIDATION_ERROR,
                        "Giá bán tối thiểu phải từ 1.000 VND.",
                        HttpStatus.BAD_REQUEST
                );
            }
            product.setPriceVnd(request.getPriceVnd());
        }

        if (request.getStockQuantity() != null) {
            int reserved = product.getReservedQuantity() != null ? product.getReservedQuantity() : 0;
            if (request.getStockQuantity() < reserved) {
                throw new BusinessException(
                        ErrorCode.VALIDATION_ERROR,
                        "Tồn kho mới (" + request.getStockQuantity() + ") không được nhỏ hơn số lượng đang giữ chỗ (" + reserved + ").",
                        HttpStatus.BAD_REQUEST
                );
            }
            product.setStockQuantity(request.getStockQuantity());
        }

        if (request.getActive() != null) {
            product.setIsActive(request.getActive());
        }

        Product saved = productRepository.save(product);
        log.info("Updated product {} (slot {}): price={}, stock={}, active={}",
                saved.getId(), saved.getSlotNumber(), saved.getPriceVnd(), saved.getStockQuantity(), saved.getIsActive());

        return AdminProductInventoryResponseDto.fromEntity(saved);
    }
}
