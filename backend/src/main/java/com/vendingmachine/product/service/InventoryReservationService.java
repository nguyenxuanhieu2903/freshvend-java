package com.vendingmachine.product.service;

import com.vendingmachine.common.exception.BusinessException;
import com.vendingmachine.common.exception.ErrorCode;
import com.vendingmachine.order.entity.Order;
import com.vendingmachine.product.entity.Product;
import com.vendingmachine.product.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Shared inventory helper for releasing stock reservations and deducting physical stock
 * under pessimistic product row locks.
 */
@Service
public class InventoryReservationService {

    private static final Logger log = LoggerFactory.getLogger(InventoryReservationService.class);

    private final ProductRepository productRepository;

    public InventoryReservationService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    /**
     * Releases reserved stock held by an order without deducting physical stock.
     *
     * @param order                the order releasing its reservation
     * @param strictValidation     when true, throws BusinessException if product is missing or reserved quantity is insufficient
     * @param clampOnInconsistency when true (non-strict mode), clamps negative reserved quantity to zero
     * @return true if a reservation was actively released
     */
    public boolean releaseReservation(Order order, boolean strictValidation, boolean clampOnInconsistency) {
        if (!order.isReservationHeld() || order.getProduct() == null) {
            return false;
        }

        UUID productId = order.getProduct().getId();
        Product product = lockProduct(productId, strictValidation);
        if (product == null) {
            return false;
        }

        int qty = resolveOrderQuantity(order);
        boolean released = applyReservationRelease(order, product, qty, strictValidation, clampOnInconsistency);
        if (released) {
            productRepository.save(product);
        }
        return released;
    }

    /**
     * Releases any active reservation and deducts physical stock once dispensing succeeds.
     */
    public void deductStockAndReleaseReservation(Order order) {
        if (order.getProduct() == null) {
            return;
        }

        UUID productId = order.getProduct().getId();
        Product product = lockProduct(productId, false);
        if (product == null) {
            return;
        }

        int qty = resolveOrderQuantity(order);
        if (order.isReservationHeld()) {
            applyReservationRelease(order, product, qty, false, true);
        }

        if (product.getStockQuantity() >= qty) {
            product.setStockQuantity(product.getStockQuantity() - qty);
        } else {
            log.error("INVENTORY INCONSISTENCY: Product {} has stockQuantity={} less than order quantity {}",
                    product.getId(), product.getStockQuantity(), qty);
            product.setStockQuantity(0);
        }

        productRepository.save(product);
        log.info("Product {} ({}) updated: stockQuantity={}, reservedQuantity={}",
                product.getId(), product.getName(), product.getStockQuantity(), product.getReservedQuantity());
    }

    private Product lockProduct(UUID productId, boolean strictValidation) {
        if (strictValidation) {
            return productRepository.findByIdForUpdate(productId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.PRODUCT_NOT_FOUND, "Không tìm thấy sản phẩm."));
        }
        return productRepository.findByIdForUpdate(productId)
                .orElseGet(() -> productRepository.findById(productId).orElse(null));
    }

    private boolean applyReservationRelease(Order order, Product product, int qty,
                                            boolean strictValidation, boolean clampOnInconsistency) {
        if (product.getReservedQuantity() >= qty) {
            product.setReservedQuantity(product.getReservedQuantity() - qty);
            order.setReservationHeld(false);
            return true;
        }

        log.error("INVENTORY INCONSISTENCY DETECTED: Order {} holds reservation of {} unit(s), but Product {} has reservedQuantity={}",
                order.getId(), qty, product.getId(), product.getReservedQuantity());

        if (strictValidation) {
            throw new BusinessException(ErrorCode.PRODUCT_OUT_OF_STOCK,
                    "Lỗi bất nhất dữ liệu tồn kho giữ chỗ. Vui lòng kiểm tra tồn kho sản phẩm.");
        }

        if (clampOnInconsistency) {
            product.setReservedQuantity(0);
            order.setReservationHeld(false);
            return true;
        }

        return false;
    }

    private int resolveOrderQuantity(Order order) {
        return order.getQuantity() != null ? order.getQuantity() : 1;
    }
}
